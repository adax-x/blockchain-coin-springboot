package com.example.blockchain.service;

import com.example.blockchain.config.BlockchainProperties;
import com.example.blockchain.crypto.CryptoUtils;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.exception.BusinessException;
import com.example.blockchain.model.Block;
import com.example.blockchain.model.Transaction;
import com.example.blockchain.model.TransactionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 持久化故障注入测试。
 * <p>在快照临时文件 {@code snapshot.json.tmp} 的位置预先创建一个同名目录，使
 * {@code repository.save} 写临时文件时必然失败，从而验证：</p>
 * <ol>
 *   <li>交易提交在"结算后持久化失败"时回滚余额、nonce 与待打包池，交易置为 FAILED；</li>
 *   <li>出块在"持久化失败"时内存与磁盘的差异行为，以及重启后由磁盘快照恢复待打包池。</li>
 * </ol>
 */
class FailureRecoveryTest {

    @TempDir
    Path tempDir;

    private LedgerService newService() {
        BlockchainProperties props = new BlockchainProperties();
        props.setChainId("test-chain");
        props.setDifficulty(1);
        props.getStorage().setPath(tempDir.resolve("snapshot.json").toString());
        props.getGenesis().setBalance(1_000_000L);
        StandardEnvironment env = new StandardEnvironment();
        env.setActiveProfiles("test");
        LedgerService service = new LedgerService(props, env);
        service.init();
        return service;
    }

    private Path tmpBlocker() {
        // 与 ChainRepository.save 中临时文件路径一致：snapshot.json.tmp
        return tempDir.resolve("snapshot.json.tmp");
    }

    private String genesisAddress() throws Exception {
        PrivateKey pk = CryptoUtils.decodePrivateKey(
                Files.readString(tempDir.resolve("genesis.key")).trim());
        return CryptoUtils.deriveAddress(CryptoUtils.derivePublicKey(pk));
    }

    private PrivateKey genesisKey() throws Exception {
        return CryptoUtils.decodePrivateKey(Files.readString(tempDir.resolve("genesis.key")).trim());
    }

    private Transaction submit(LedgerService service, String from, PrivateKey key, String to, long amount, long nonce) {
        long ts = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(from, to, amount, nonce, ts, "test-chain");
        String signature = CryptoUtils.sign(canonical, key);
        return service.submitTransaction(from, to, amount, nonce, ts, signature);
    }

    @Test
    void submitRollsBackWhenSnapshotSaveFails() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = genesisKey();
        AccountCreateResponse alice = service.createAccount();

        Files.createDirectory(tmpBlocker()); // 让随后的快照写入失败

        long ts = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(genesis, alice.getAddress(), 100, 0, ts, "test-chain");
        String signature = CryptoUtils.sign(canonical, genesisKey);
        String txId = CryptoUtils.computeTxId(canonical, signature);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitTransaction(genesis, alice.getAddress(), 100, 0, ts, signature));
        assertEquals(500, e.getCode());
        assertTrue(e.getMessage().contains("已回滚"), e.getMessage());

        // 余额、nonce、待打包池全部还原；交易仅留 FAILED 痕迹
        assertEquals(1_000_000L, service.getAccount(genesis).getBalance());
        assertEquals(0L, service.getAccount(genesis).getNonce());
        assertEquals(0L, service.getAccount(alice.getAddress()).getBalance());
        assertTrue(service.listPending().isEmpty());
        Transaction failed = service.getTransaction(txId);
        assertEquals(TransactionStatus.FAILED, failed.getStatus());
        assertNull(failed.getBlockHeight());
        assertNull(failed.getConfirmedAt());

        // 故障排除后，同一 nonce 可以正常提交（说明 nonce 已正确回滚）
        Files.delete(tmpBlocker());
        Transaction ok = submit(service, genesis, genesisKey, alice.getAddress(), 100, 0);
        assertEquals(TransactionStatus.PENDING, ok.getStatus());
        assertEquals(999_900L, service.getAccount(genesis).getBalance());
        assertEquals(1L, service.getAccount(genesis).getNonce());
        assertEquals(100L, service.getAccount(alice.getAddress()).getBalance());

        // 重启后：成功交易与 FAILED 留痕一并从快照恢复，待打包池与链校验正常
        LedgerService restarted = newService();
        assertEquals(TransactionStatus.PENDING, restarted.getTransaction(ok.getTxId()).getStatus());
        assertEquals(TransactionStatus.FAILED, restarted.getTransaction(txId).getStatus());
        assertEquals(1, restarted.listPending().size());
        assertEquals(100L, restarted.getAccount(alice.getAddress()).getBalance());
        assertTrue(restarted.validateChain().isValid());
    }

    @Test
    void mineFailureLeavesMemoryDivergedButRestartRecoversPendingPool() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = genesisKey();
        AccountCreateResponse alice = service.createAccount();

        Transaction tx = submit(service, genesis, genesisKey, alice.getAddress(), 100, 0);
        assertEquals(TransactionStatus.PENDING, tx.getStatus());

        Files.createDirectory(tmpBlocker()); // 让出块后的快照写入失败
        assertThrows(IllegalStateException.class, service::mineBlock);

        // 失败后的内存状态：区块已追加、交易已确认、池已清空（设计上的已知行为）
        assertEquals(2, service.listBlocks().size());
        assertEquals(TransactionStatus.CONFIRMED, service.getTransaction(tx.getTxId()).getStatus());
        assertTrue(service.listPending().isEmpty());

        // 磁盘快照仍是提交成功那一刻的状态：只有创世块、交易仍为 PENDING
        Files.delete(tmpBlocker());
        LedgerService restarted = newService();
        assertEquals(1, restarted.listBlocks().size());
        Transaction restored = restarted.getTransaction(tx.getTxId());
        assertEquals(TransactionStatus.PENDING, restored.getStatus());
        assertNull(restored.getBlockHeight());
        assertEquals(1, restarted.listPending().size());
        assertEquals(999_900L, restarted.getAccount(genesis).getBalance());
        assertEquals(100L, restarted.getAccount(alice.getAddress()).getBalance());
        assertTrue(restarted.validateChain().isValid());

        // 重启后重新出块成功，交易最终确认
        Block block = restarted.mineBlock();
        assertEquals(1, block.getHeight());
        assertEquals(1, block.getTransactions().size());
        assertEquals(TransactionStatus.CONFIRMED, restarted.getTransaction(tx.getTxId()).getStatus());
        assertTrue(restarted.validateChain().isValid());
    }
}

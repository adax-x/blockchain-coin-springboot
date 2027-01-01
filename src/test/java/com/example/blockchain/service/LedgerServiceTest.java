package com.example.blockchain.service;

import com.example.blockchain.config.BlockchainProperties;
import com.example.blockchain.crypto.CryptoUtils;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.dto.ValidationResult;
import com.example.blockchain.exception.BusinessException;
import com.example.blockchain.model.Transaction;
import com.example.blockchain.model.TransactionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 核心流程集成测试：注册 → 创世转账 → 签名 → 入池结算 → 出块 → 查询 → 链校验 → 篡改检测 → 重启恢复。
 */
class LedgerServiceTest {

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

    private String genesisPrivateKey() throws Exception {
        return Files.readString(tempDir.resolve("genesis.key")).trim();
    }

    private String genesisAddress() throws Exception {
        PrivateKey pk = CryptoUtils.decodePrivateKey(genesisPrivateKey());
        return CryptoUtils.deriveAddress(CryptoUtils.derivePublicKey(pk));
    }

    private Transaction signAndSubmit(LedgerService service, String from, PrivateKey fromKey,
                                      String to, long amount, long nonce) {
        long timestamp = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(from, to, amount, nonce, timestamp, "test-chain");
        String signature = CryptoUtils.sign(canonical, fromKey);
        return service.submitTransaction(from, to, amount, nonce, timestamp, signature);
    }

    @Test
    void fullFlow() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(genesisPrivateKey());

        // 注册接收账户
        AccountCreateResponse alice = service.createAccount();

        // 创世账户转账 100 给 alice（简化确认模型：立即结算）
        Transaction tx = signAndSubmit(service, genesis, genesisKey, alice.getAddress(), 100, 0);
        assertEquals(TransactionStatus.PENDING, tx.getStatus());
        assertEquals(1_000_000L - 100, service.getAccount(genesis).getBalance());
        assertEquals(100, service.getAccount(alice.getAddress()).getBalance());
        assertEquals(1, service.getAccount(genesis).getNonce());

        // 出块
        var block = service.mineBlock();
        assertEquals(1, block.getHeight());
        assertEquals(TransactionStatus.CONFIRMED, service.getTransaction(tx.getTxId()).getStatus());
        assertEquals(Long.valueOf(1), service.getTransaction(tx.getTxId()).getBlockHeight());

        // 链校验通过
        assertTrue(service.validateChain().isValid());

        // 篡改演示：副本被篡改 -> 校验失败，原链不受影响
        ValidationResult tampered = service.tamperDemo();
        assertFalse(tampered.isValid());
        assertTrue(service.validateChain().isValid());
    }

    @Test
    void nonceReplayRejected() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(genesisPrivateKey());
        AccountCreateResponse alice = service.createAccount();

        signAndSubmit(service, genesis, genesisKey, alice.getAddress(), 100, 0);
        BusinessException e = assertThrows(BusinessException.class,
                () -> signAndSubmit(service, genesis, genesisKey, alice.getAddress(), 50, 0));
        assertTrue(e.getMessage().contains("nonce 错误"));
    }

    @Test
    void invalidSignatureRejected() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        AccountCreateResponse alice = service.createAccount();

        long timestamp = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(genesis, alice.getAddress(), 100, 0, timestamp, "test-chain");
        String wrongSig = CryptoUtils.sign(canonical, CryptoUtils.generateKeyPair().getPrivate());

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitTransaction(genesis, alice.getAddress(), 100, 0, timestamp, wrongSig));
        assertTrue(e.getMessage().contains("签名无效"));
        // 状态未被改动
        assertEquals(1_000_000L, service.getAccount(genesis).getBalance());
    }

    @Test
    void insufficientBalanceRejected() throws Exception {
        LedgerService service = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(genesisPrivateKey());
        AccountCreateResponse alice = service.createAccount();

        BusinessException e = assertThrows(BusinessException.class,
                () -> signAndSubmit(service, genesis, genesisKey, alice.getAddress(), 2_000_000L, 0));
        assertTrue(e.getMessage().contains("余额不足"));
    }

    @Test
    void mineEmptyPoolRejected() {
        LedgerService service = newService();
        BusinessException e = assertThrows(BusinessException.class, service::mineBlock);
        assertTrue(e.getMessage().contains("交易池为空"));
    }

    @Test
    void restartRestorePendingPool() throws Exception {
        LedgerService service1 = newService();
        String genesis = genesisAddress();
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(genesisPrivateKey());
        AccountCreateResponse alice = service1.createAccount();

        Transaction tx = signAndSubmit(service1, genesis, genesisKey, alice.getAddress(), 100, 0);
        // 不出块，保持 PENDING

        // 模拟重启：用同一目录重建服务，验证余额、PENDING 池与链完整性均恢复
        LedgerService service2 = newService();
        assertEquals(100, service2.getAccount(alice.getAddress()).getBalance());
        assertEquals(TransactionStatus.PENDING, service2.getTransaction(tx.getTxId()).getStatus());
        assertEquals(1, service2.listPending().size());
        assertTrue(service2.validateChain().isValid());
    }
}

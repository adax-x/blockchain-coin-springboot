package com.example.blockchain.service;

import com.example.blockchain.config.BlockchainProperties;
import com.example.blockchain.crypto.CryptoUtils;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.model.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 链完整性校验的篡改矩阵测试。
 * <p>先构造一条包含创世块和 1 个出块（2 笔交易）的合法链并落盘为快照，
 * 然后直接修改快照 JSON 中的某一个字段模拟磁盘篡改，再以新服务实例重新加载，
 * 断言启动时链校验失败并给出预期数量的异常明细（共 N 处异常）。</p>
 */
class ChainTamperDetectionTest {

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

    /** 构造合法链：创世块 + 区块 1（创世→Alice 100、Alice→Bob 30），并返回快照根 JSON。 */
    private ObjectNode buildValidSnapshot() throws Exception {
        LedgerService service = newService();
        AccountCreateResponse alice = service.createAccount();
        AccountCreateResponse bob = service.createAccount();
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(
                Files.readString(tempDir.resolve("genesis.key")).trim());
        String genesis = CryptoUtils.deriveAddress(CryptoUtils.derivePublicKey(genesisKey));
        PrivateKey aliceKey = CryptoUtils.decodePrivateKey(alice.getPrivateKey());

        submit(service, genesis, genesisKey, alice.getAddress(), 100, 0);
        submit(service, alice.getAddress(), aliceKey, bob.getAddress(), 30, 0);
        service.mineBlock();

        return (ObjectNode) new ObjectMapper().readTree(tempDir.resolve("snapshot.json").toFile());
    }

    private void submit(LedgerService service, String from, PrivateKey key, String to, long amount, long nonce) {
        long ts = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(from, to, amount, nonce, ts, "test-chain");
        Transaction tx = service.submitTransaction(from, to, amount, nonce, ts, CryptoUtils.sign(canonical, key));
        assertTrue(tx.getTxId() != null);
    }

    private static ObjectNode block(ObjectNode root, int index) {
        return (ObjectNode) root.get("blocks").get(index);
    }

    private static ObjectNode tx(ObjectNode root, int blockIndex, int txIndex) {
        return (ObjectNode) block(root, blockIndex).get("transactions").get(txIndex);
    }

    private static String flipLastChar(String hex) {
        char last = hex.charAt(hex.length() - 1);
        return hex.substring(0, hex.length() - 1) + (last == '0' ? '1' : '0');
    }

    static Stream<Arguments> tamperCases() {
        return Stream.of(
                // ---------- 交易正文 / 签名：由 txId 重算捕获 ----------
                Arguments.of("交易金额 +1", (Consumer<ObjectNode>) r -> {
                    ObjectNode t = tx(r, 1, 0);
                    t.put("amount", t.get("amount").asLong() + 1);
                }, 1),
                Arguments.of("收款方地址被替换", (Consumer<ObjectNode>) r ->
                        tx(r, 1, 0).put("to", "0x" + "d".repeat(64)), 1),
                Arguments.of("交易 nonce 被改", (Consumer<ObjectNode>) r ->
                        tx(r, 1, 0).put("nonce", 1L), 1),
                Arguments.of("交易时间戳 +1", (Consumer<ObjectNode>) r -> {
                    ObjectNode t = tx(r, 1, 0);
                    t.put("timestamp", t.get("timestamp").asLong() + 1);
                }, 1),
                Arguments.of("交易签名被替换", (Consumer<ObjectNode>) r ->
                        tx(r, 1, 0).put("signature", "AAAA"), 1),
                // ---------- 交易 ID / 交易列表：由 Merkle 根与 txId 重算捕获 ----------
                Arguments.of("txId 被替换", (Consumer<ObjectNode>) r ->
                        tx(r, 1, 0).put("txId", "f".repeat(64)), 2),
                Arguments.of("区块内删去一笔交易", (Consumer<ObjectNode>) r ->
                        ((ArrayNode) block(r, 1).get("transactions")).remove(1), 1),
                Arguments.of("区块内交易顺序被交换", (Consumer<ObjectNode>) r -> {
                    ArrayNode arr = (ArrayNode) block(r, 1).get("transactions");
                    var first = arr.get(0);
                    arr.set(0, arr.get(1));
                    arr.set(1, first);
                }, 1),
                // ---------- 区块头字段：由区块哈希 / 衔接 / PoW 捕获 ----------
                Arguments.of("区块 merkleRoot 被替换", (Consumer<ObjectNode>) r ->
                        block(r, 1).put("merkleRoot", "e".repeat(64)), 2),
                Arguments.of("区块 timestamp +1", (Consumer<ObjectNode>) r -> {
                    ObjectNode b = block(r, 1);
                    b.put("timestamp", b.get("timestamp").asLong() + 1);
                }, 1),
                Arguments.of("区块 blockNonce +1", (Consumer<ObjectNode>) r -> {
                    ObjectNode b = block(r, 1);
                    b.put("blockNonce", b.get("blockNonce").asLong() + 1);
                }, 1),
                Arguments.of("区块 difficulty 改为 0", (Consumer<ObjectNode>) r ->
                        block(r, 1).put("difficulty", 0), 1),
                Arguments.of("区块 previousHash 被替换", (Consumer<ObjectNode>) r ->
                        block(r, 1).put("previousHash", "a".repeat(64)), 2),
                Arguments.of("区块 hash 被替换", (Consumer<ObjectNode>) r -> {
                    ObjectNode b = block(r, 1);
                    b.put("hash", flipLastChar(b.get("hash").asText()));
                }, 1),
                // ---------- 创世块：由创世约定与哈希重算捕获 ----------
                Arguments.of("创世块 previousHash 被替换", (Consumer<ObjectNode>) r ->
                        block(r, 0).put("previousHash", "1".repeat(64)), 2),
                Arguments.of("创世块 merkleRoot 被替换", (Consumer<ObjectNode>) r ->
                        block(r, 0).put("merkleRoot", "e".repeat(64)), 2),
                Arguments.of("创世块 hash 被替换", (Consumer<ObjectNode>) r -> {
                    ObjectNode b = block(r, 0);
                    b.put("hash", flipLastChar(b.get("hash").asText()));
                }, 2) // 创世块哈希不一致 + 区块 1 的 previousHash 与前块不衔接
        );
    }

    @ParameterizedTest(name = "{0} → 拒绝启动，共 {2} 处异常")
    @MethodSource("tamperCases")
    void tamperedSnapshotIsRejectedOnStartup(String name, Consumer<ObjectNode> mutator, int expectedDetails) throws Exception {
        ObjectNode root = buildValidSnapshot();
        mutator.accept(root);
        ObjectMapper mapper = new ObjectMapper();
        mapper.writerWithDefaultPrettyPrinter().writeValue(tempDir.resolve("snapshot.json").toFile(), root);

        IllegalStateException e = assertThrows(IllegalStateException.class, this::newService);
        assertTrue(e.getMessage().contains("链完整性校验失败，拒绝启动"), e.getMessage());
        assertTrue(e.getMessage().contains("共 " + expectedDetails + " 处异常"),
                name + " 预期 " + expectedDetails + " 处异常，实际：" + e.getMessage());
    }
}

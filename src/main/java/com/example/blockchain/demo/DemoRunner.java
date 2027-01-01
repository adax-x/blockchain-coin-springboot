package com.example.blockchain.demo;

import com.example.blockchain.config.BlockchainProperties;
import com.example.blockchain.crypto.CryptoUtils;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.dto.ValidationResult;
import com.example.blockchain.model.Block;
import com.example.blockchain.model.Transaction;
import com.example.blockchain.service.LedgerService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.PrivateKey;

/**
 * 一键演示（仅 demo profile 激活）。
 * <p>启动后自动跑通：注册账户 → 创世转账 → 签名结算入池 → PoW 出块 → 链校验 → 防篡改检测，
 * 并将结果打印为清晰的分步演示稿。</p>
 */
@Component
@Profile("demo")
public class DemoRunner implements CommandLineRunner {

    /** 显式使用 UTF-8 输出，避免与 Logback 编码不一致导致中文乱码 */
    private final PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);

    private final LedgerService ledgerService;
    private final BlockchainProperties props;

    public DemoRunner(LedgerService ledgerService, BlockchainProperties props) {
        this.ledgerService = ledgerService;
        this.props = props;
    }

    @Override
    public void run(String... args) throws Exception {
        out.println();
        out.println("================ 基于 Spring Boot 的简化数字货币交易系统 · 演示 ================");

        // 演示账本需为全新，避免 nonce 冲突
        if (ledgerService.listBlocks().size() > 1) {
            out.println("[提示] 演示账本已有数据，请删除 data/demo 目录后重新运行演示。");
            out.println("================================================================================");
            return;
        }

        // [1] 注册账户
        AccountCreateResponse alice = ledgerService.createAccount();
        AccountCreateResponse bob = ledgerService.createAccount();
        out.println();
        out.println("[1] 注册账户（生成 RSA 密钥对，私钥仅返回一次）");
        out.println("    Alice: " + alice.getAddress());
        out.println("    Bob:   " + bob.getAddress());

        // [2] 创世账户
        PrivateKey genesisKey = CryptoUtils.decodePrivateKey(readGenesisPrivateKey());
        String genesis = CryptoUtils.deriveAddress(CryptoUtils.derivePublicKey(genesisKey));
        out.println();
        out.println("[2] 创世账户（初始供应量，无挖矿发行）");
        out.println("    地址: " + genesis);
        out.println("    初始余额: " + ledgerService.getAccount(genesis).getBalance());

        // [3] 创世 -> Alice 转账 100
        Transaction tx1 = submit(genesis, genesisKey, alice.getAddress(), 100, 0);
        out.println();
        out.println("[3] 创世账户 -> Alice 转账 100（签名 + nonce=0）");
        out.println("    交易ID: " + tx1.getTxId());
        out.println("    状态: " + tx1.getStatus() + "（已结算入池）");
        out.println("    创世余额: " + ledgerService.getAccount(genesis).getBalance()
                + "，nonce=" + ledgerService.getAccount(genesis).getNonce());
        out.println("    Alice 余额: " + ledgerService.getAccount(alice.getAddress()).getBalance());

        // [4] Alice -> Bob 转账 30
        PrivateKey aliceKey = CryptoUtils.decodePrivateKey(alice.getPrivateKey());
        Transaction tx2 = submit(alice.getAddress(), aliceKey, bob.getAddress(), 30, 0);
        out.println();
        out.println("[4] Alice -> Bob 转账 30（用 Alice 私钥签名，nonce=0）");
        out.println("    交易ID: " + tx2.getTxId());
        out.println("    状态: " + tx2.getStatus());
        out.println("    Alice 余额: " + ledgerService.getAccount(alice.getAddress()).getBalance()
                + "，nonce=" + ledgerService.getAccount(alice.getAddress()).getNonce());
        out.println("    Bob 余额: " + ledgerService.getAccount(bob.getAddress()).getBalance());

        // [5] PoW 出块
        Block block = ledgerService.mineBlock();
        out.println();
        out.println("[5] PoW 出块（打包 2 笔交易）");
        out.println("    区块高度: " + block.getHeight());
        out.println("    区块哈希: " + block.getHash());
        out.println("    Merkle 根: " + block.getMerkleRoot());
        out.println("    交易状态: 2 笔 CONFIRMED");

        // [6] 链完整性校验
        ValidationResult valid = ledgerService.validateChain();
        out.println();
        out.println("[6] 链完整性校验");
        out.println("    结果: " + (valid.isValid() ? "通过 ✓" : "失败 ✗"));

        // [7] 防篡改检测
        ValidationResult tampered = ledgerService.tamperDemo();
        ValidationResult recheck = ledgerService.validateChain();
        out.println();
        out.println("[7] 防篡改检测（内存副本，不污染账本）");
        out.println("    篡改后校验: " + (tampered.isValid() ? "通过 ✗（异常）" : "失败 ✓（检测到篡改）"));
        out.println("    原链复核:   " + (recheck.isValid() ? "通过 ✓" : "失败 ✗"));

        // [8] 最终状态
        out.println();
        out.println("[8] 最终状态");
        out.println("    创世: 余额 " + ledgerService.getAccount(genesis).getBalance()
                + ", nonce=" + ledgerService.getAccount(genesis).getNonce());
        out.println("    Alice: 余额 " + ledgerService.getAccount(alice.getAddress()).getBalance()
                + ", nonce=" + ledgerService.getAccount(alice.getAddress()).getNonce());
        out.println("    Bob:   余额 " + ledgerService.getAccount(bob.getAddress()).getBalance()
                + ", nonce=" + ledgerService.getAccount(bob.getAddress()).getNonce());
        out.println("    区块数: " + ledgerService.listBlocks().size() + "（创世块 + 1 个出块）");
        out.println();
        out.println("================ 演示结束 ================");
        out.println();
    }

    private Transaction submit(String from, PrivateKey key, String to, long amount, long nonce) {
        long ts = System.currentTimeMillis();
        String canonical = CryptoUtils.canonicalTransaction(from, to, amount, nonce, ts, props.getChainId());
        String signature = CryptoUtils.sign(canonical, key);
        return ledgerService.submitTransaction(from, to, amount, nonce, ts, signature);
    }

    private String readGenesisPrivateKey() throws Exception {
        String envKey = System.getenv("GENESIS_PRIVATE_KEY");
        if (envKey != null && !envKey.isBlank()) {
            return envKey;
        }
        Path keyFile = Paths.get(props.getStorage().getPath()).toAbsolutePath().getParent().resolve("genesis.key");
        return Files.readString(keyFile).trim();
    }
}

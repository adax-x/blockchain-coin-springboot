package com.example.blockchain.service;

import com.example.blockchain.common.Constants;
import com.example.blockchain.config.BlockchainProperties;
import com.example.blockchain.crypto.CryptoUtils;
import com.example.blockchain.crypto.MerkleUtils;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.dto.BlockSummaryResponse;
import com.example.blockchain.dto.ValidationResult;
import com.example.blockchain.exception.BusinessException;
import com.example.blockchain.model.Account;
import com.example.blockchain.model.Block;
import com.example.blockchain.model.ChainState;
import com.example.blockchain.model.Transaction;
import com.example.blockchain.model.TransactionStatus;
import com.example.blockchain.repository.ChainRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * 账本核心服务：持有链状态、全局锁、账户/交易/账本/持久化与并发控制。
 * <p>采用简化确认模型：交易提交校验通过后立即结算余额并自增 nonce，出块只负责打包上链。</p>
 */
@Service
public class LedgerService {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);

    private final BlockchainProperties props;
    private final Environment environment;
    private final ChainRepository repository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 全局锁：串行化交易提交、出块、持久化等临界区，避免并发结算导致余额超扣 */
    private final ReentrantLock lock = new ReentrantLock();

    /** 链状态（启动时初始化后不再替换引用） */
    private volatile ChainState state;

    public LedgerService(BlockchainProperties props, Environment environment) {
        this.props = props;
        this.environment = environment;
        this.repository = new ChainRepository(props.getStorage().getPath());
    }

    /**
     * 启动初始化：加载快照并校验链完整性；无快照则初始化创世账户与创世块。
     */
    @PostConstruct
    public void init() {
        ChainState loaded = repository.load();
        if (loaded != null) {
            ValidationResult vr = validateChainInternal(loaded);
            if (!vr.isValid()) {
                log.error("链完整性校验失败详情：{}", vr.getDetails());
                throw new IllegalStateException("链完整性校验失败，拒绝启动：" + vr.getMessage());
            }
            this.state = loaded;
            log.info("已从快照恢复：区块 {} 个，账户 {} 个，交易 {} 笔，待打包 {} 笔",
                    loaded.getBlocks().size(), loaded.getAccounts().size(),
                    loaded.getTransactions().size(), loaded.getPendingPool().size());
        } else {
            ChainState fresh = new ChainState();
            initGenesisAccount(fresh);
            initGenesisBlock(fresh);
            this.state = fresh;
            repository.save(fresh);
            log.info("已初始化创世账户与创世块");
        }
    }

    // ------------------------------------------------------------------
    // 账户
    // ------------------------------------------------------------------

    public AccountCreateResponse createAccount() {
        lock.lock();
        try {
            KeyPair keyPair = CryptoUtils.generateKeyPair();
            PublicKey publicKey = keyPair.getPublic();
            String publicKeyB64 = CryptoUtils.encodePublicKey(publicKey);
            String address = CryptoUtils.deriveAddress(publicKey);

            Account account = new Account(address, publicKeyB64, 0L, 0L, System.currentTimeMillis());
            state.getAccounts().put(address, account);
            repository.save(state);

            AccountCreateResponse resp = new AccountCreateResponse();
            resp.setAddress(address);
            resp.setPublicKey(publicKeyB64);
            resp.setPrivateKey(CryptoUtils.encodePrivateKey(keyPair.getPrivate()));
            resp.setBalance(0L);
            resp.setNonce(0L);
            resp.setCreatedAt(account.getCreatedAt());
            resp.setNote("私钥仅本次返回，请自行妥善保存，服务端不持久化私钥");
            return resp;
        } finally {
            lock.unlock();
        }
    }

    public Account getAccount(String address) {
        lock.lock();
        try {
            Account account = state.getAccounts().get(address);
            if (account == null) {
                throw new BusinessException(404, "账户不存在：" + address);
            }
            return account;
        } finally {
            lock.unlock();
        }
    }

    public List<Account> getAllAccounts() {
        lock.lock();
        try {
            return new ArrayList<>(state.getAccounts().values());
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------------------------------------------
    // 交易
    // ------------------------------------------------------------------

    /**
     * 提交交易：校验 → 结算（扣余额、加余额、nonce 自增）→ 入池 → 持久化。
     * 校验失败的交易不落账、不改动任何状态。
     */
    public Transaction submitTransaction(String from, String to, long amount, long nonce, long timestamp, String signature) {
        lock.lock();
        try {
            if (amount <= 0) {
                throw new BusinessException("金额必须为正整数");
            }
            if (!isValidAddress(from)) {
                throw new BusinessException("发送方地址非法");
            }
            if (!isValidAddress(to)) {
                throw new BusinessException("接收方地址非法");
            }

            Account sender = state.getAccounts().get(from);
            if (sender == null) {
                throw new BusinessException("发送方账户不存在：" + from);
            }
            Account receiver = state.getAccounts().get(to);
            if (receiver == null) {
                throw new BusinessException("接收方账户不存在：" + to);
            }

            String canonical = CryptoUtils.canonicalTransaction(from, to, amount, nonce, timestamp, props.getChainId());
            String txId = CryptoUtils.computeTxId(canonical, signature);

            PublicKey senderPublicKey;
            try {
                senderPublicKey = CryptoUtils.decodePublicKey(sender.getPublicKey());
            } catch (Exception e) {
                throw new BusinessException("发送方公钥解析失败");
            }
            if (!CryptoUtils.verify(canonical, signature, senderPublicKey)) {
                throw new BusinessException("签名无效");
            }
            if (nonce != sender.getNonce()) {
                throw new BusinessException("nonce 错误：期望 " + sender.getNonce() + "，实际 " + nonce);
            }
            if (sender.getBalance() < amount) {
                throw new BusinessException("余额不足：可用 " + sender.getBalance());
            }

            // 结算
            sender.setBalance(sender.getBalance() - amount);
            receiver.setBalance(receiver.getBalance() + amount);
            sender.setNonce(sender.getNonce() + 1);

            Transaction tx = new Transaction();
            tx.setTxId(txId);
            tx.setFrom(from);
            tx.setTo(to);
            tx.setAmount(amount);
            tx.setNonce(nonce);
            tx.setTimestamp(timestamp);
            tx.setSignature(signature);
            tx.setStatus(TransactionStatus.PENDING);
            tx.setBlockHeight(null);
            tx.setConfirmedAt(null);

            state.getTransactions().put(txId, tx);
            state.getPendingPool().add(txId);

            try {
                repository.save(state);
            } catch (RuntimeException e) {
                // 回滚：还原余额与 nonce，交易置 FAILED（仅留痕）
                sender.setBalance(sender.getBalance() + amount);
                receiver.setBalance(receiver.getBalance() - amount);
                sender.setNonce(sender.getNonce() - 1);
                state.getPendingPool().remove(txId);
                tx.setStatus(TransactionStatus.FAILED);
                tx.setBlockHeight(null);
                tx.setConfirmedAt(null);
                throw new BusinessException(500, "交易结算后持久化失败，已回滚：" + e.getMessage());
            }
            return tx;
        } finally {
            lock.unlock();
        }
    }

    public Transaction getTransaction(String txId) {
        lock.lock();
        try {
            Transaction tx = state.getTransactions().get(txId);
            if (tx == null) {
                throw new BusinessException(404, "交易不存在：" + txId);
            }
            return tx;
        } finally {
            lock.unlock();
        }
    }

    public List<Transaction> listTransactions(String address, String status) {
        lock.lock();
        try {
            return state.getTransactions().values().stream()
                    .filter(tx -> address == null || address.isBlank()
                            || tx.getFrom().equals(address) || tx.getTo().equals(address))
                    .filter(tx -> status == null || status.isBlank()
                            || tx.getStatus().name().equalsIgnoreCase(status))
                    .collect(Collectors.toList());
        } finally {
            lock.unlock();
        }
    }

    public List<Transaction> listPending() {
        lock.lock();
        try {
            List<Transaction> result = new ArrayList<>();
            for (String id : state.getPendingPool()) {
                Transaction tx = state.getTransactions().get(id);
                if (tx != null) {
                    result.add(tx);
                }
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------------------------------------------
    // 账本
    // ------------------------------------------------------------------

    /**
     * 出块：从待打包池按顺序打包交易，计算 Merkle 根与 PoW，追加到链尾。
     * 空交易池拒绝出块。
     */
    public Block mineBlock() {
        lock.lock();
        try {
            if (state.getPendingPool().isEmpty()) {
                throw new BusinessException("交易池为空，无法出块");
            }
            List<Transaction> txs = new ArrayList<>();
            for (String id : state.getPendingPool()) {
                Transaction tx = state.getTransactions().get(id);
                if (tx != null) {
                    txs.add(tx);
                }
            }
            if (txs.isEmpty()) {
                throw new BusinessException("交易池为空，无法出块");
            }

            List<Block> blocks = state.getBlocks();
            Block last = blocks.get(blocks.size() - 1);
            long height = last.getHeight() + 1;
            String previousHash = last.getHash();

            List<String> leaves = txs.stream().map(Transaction::getTxId).collect(Collectors.toList());
            String merkleRoot = MerkleUtils.computeMerkleRoot(leaves);
            long timestamp = System.currentTimeMillis();
            int difficulty = props.getDifficulty();

            long blockNonce = 0;
            long attempts = 0;
            long startNanos = System.nanoTime();
            String hash;
            while (true) {
                hash = CryptoUtils.computeBlockHash(height, previousHash, merkleRoot, timestamp, blockNonce, difficulty);
                attempts++;
                if (hash.startsWith("0".repeat(difficulty))) {
                    break;
                }
                blockNonce++;
            }
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
            log.info("出块成功：高度 {}，交易 {} 笔，PoW 尝试 {} 次，耗时 {} ms", height, txs.size(), attempts, elapsedMs);

            Block block = new Block();
            block.setHeight(height);
            block.setPreviousHash(previousHash);
            block.setMerkleRoot(merkleRoot);
            block.setTransactions(txs);
            block.setTimestamp(timestamp);
            block.setBlockNonce(blockNonce);
            block.setDifficulty(difficulty);
            block.setHash(hash);

            blocks.add(block);
            for (Transaction tx : txs) {
                tx.setStatus(TransactionStatus.CONFIRMED);
                tx.setBlockHeight(height);
                tx.setConfirmedAt(timestamp);
            }
            state.getPendingPool().clear();
            repository.save(state);
            return block;
        } finally {
            lock.unlock();
        }
    }

    public List<BlockSummaryResponse> listBlocks() {
        lock.lock();
        try {
            List<BlockSummaryResponse> result = new ArrayList<>();
            for (Block b : state.getBlocks()) {
                result.add(BlockSummaryResponse.from(b));
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    public Block getBlock(long height) {
        lock.lock();
        try {
            for (Block b : state.getBlocks()) {
                if (b.getHeight() == height) {
                    return b;
                }
            }
            throw new BusinessException(404, "区块不存在：高度 " + height);
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------------------------------------------
    // 链校验与篡改演示
    // ------------------------------------------------------------------

    public ValidationResult validateChain() {
        lock.lock();
        try {
            return validateChainInternal(state);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 篡改演示：仅在 demo/test profile 开放。只修改内存副本并返回校验结果，不污染全局状态。
     */
    public ValidationResult tamperDemo() {
        lock.lock();
        try {
            assertDemoProfile();
            ChainState copy = deepCopy(state);
            if (copy.getBlocks().size() > 1) {
                Block b = copy.getBlocks().get(1);
                if (b.getTransactions() != null && !b.getTransactions().isEmpty()) {
                    b.getTransactions().get(0).setAmount(b.getTransactions().get(0).getAmount() + 1);
                } else {
                    b.setMerkleRoot(Constants.ZERO_HASH);
                }
            } else if (!copy.getBlocks().isEmpty()) {
                copy.getBlocks().get(0).setMerkleRoot(Constants.ZERO_HASH);
            }
            return validateChainInternal(copy);
        } finally {
            lock.unlock();
        }
    }

    private void assertDemoProfile() {
        String[] profiles = environment == null ? new String[0] : environment.getActiveProfiles();
        for (String p : profiles) {
            if ("demo".equals(p) || "test".equals(p)) {
                return;
            }
        }
        throw new BusinessException(403, "该接口仅在 demo/test profile 下开放");
    }

    /**
     * 链完整性校验：验证账本结构（哈希重算、前向衔接、Merkle 根、PoW 难度、创世块衔接），
     * 并对每笔交易重算 txId（含签名）以检测交易内容是否被篡改。
     * 注意：此处不重新做签名验签，也不校验余额合法性（这两者在提交交易时校验）。
     */
    private ValidationResult validateChainInternal(ChainState s) {
        List<String> details = new ArrayList<>();
        if (s.getBlocks() == null || s.getBlocks().isEmpty()) {
            return ValidationResult.fail(List.of("链为空"));
        }
        String chainId = props.getChainId();
        for (int i = 0; i < s.getBlocks().size(); i++) {
            Block b = s.getBlocks().get(i);

            List<String> leaves = new ArrayList<>();
            if (b.getTransactions() != null) {
                for (Transaction tx : b.getTransactions()) {
                    String canonical = CryptoUtils.canonicalTransaction(tx.getFrom(), tx.getTo(), tx.getAmount(),
                            tx.getNonce(), tx.getTimestamp(), chainId);
                    String recomputedTxId = CryptoUtils.computeTxId(canonical, tx.getSignature());
                    if (!recomputedTxId.equals(tx.getTxId())) {
                        details.add("区块 " + b.getHeight() + " 交易 " + tx.getTxId() + " 的 txId 与内容不一致（交易可能被篡改）");
                    }
                    leaves.add(tx.getTxId());
                }
            }
            String merkle = MerkleUtils.computeMerkleRoot(leaves);
            if (!merkle.equals(b.getMerkleRoot())) {
                details.add("区块 " + b.getHeight() + " 的 Merkle 根不一致");
            }

            String hash = CryptoUtils.computeBlockHash(b.getHeight(), b.getPreviousHash(), b.getMerkleRoot(),
                    b.getTimestamp(), b.getBlockNonce(), b.getDifficulty());
            if (!hash.equals(b.getHash())) {
                details.add("区块 " + b.getHeight() + " 的哈希不一致");
            }

            if (i == 0) {
                if (!Constants.ZERO_HASH.equals(b.getPreviousHash())) {
                    details.add("创世块 previousHash 应为 64 个 0");
                }
            } else {
                Block prev = s.getBlocks().get(i - 1);
                if (!prev.getHash().equals(b.getPreviousHash())) {
                    details.add("区块 " + b.getHeight() + " 的 previousHash 与前一块哈希不衔接");
                }
                if (!b.getHash().startsWith("0".repeat(b.getDifficulty()))) {
                    details.add("区块 " + b.getHeight() + " 的 PoW 难度不满足");
                }
            }
        }
        if (details.isEmpty()) {
            return ValidationResult.ok();
        }
        return ValidationResult.fail(details);
    }

    // ------------------------------------------------------------------
    // 创世初始化
    // ------------------------------------------------------------------

    private void initGenesisAccount(ChainState fresh) {
        String envKey = System.getenv("GENESIS_PRIVATE_KEY");
        PrivateKey privateKey;
        boolean generated = false;

        Path keyFile = repository.getSnapshotPath().getParent().resolve("genesis.key");

        if (envKey != null && !envKey.isBlank()) {
            privateKey = CryptoUtils.decodePrivateKey(envKey);
        } else if (Files.exists(keyFile)) {
            try {
                privateKey = CryptoUtils.decodePrivateKey(Files.readString(keyFile).trim());
            } catch (IOException e) {
                throw new IllegalStateException("读取创世私钥文件失败：" + e.getMessage(), e);
            }
        } else {
            KeyPair keyPair = CryptoUtils.generateKeyPair();
            privateKey = keyPair.getPrivate();
            try {
                Files.createDirectories(keyFile.getParent());
                Files.writeString(keyFile, CryptoUtils.encodePrivateKey(privateKey), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException("写入创世私钥文件失败：" + e.getMessage(), e);
            }
            generated = true;
        }

        PublicKey publicKey = CryptoUtils.derivePublicKey(privateKey);
        String address = CryptoUtils.deriveAddress(publicKey);

        String configured = props.getGenesis().getAddress();
        if (configured != null && !configured.isBlank() && !configured.equals(address)) {
            throw new IllegalStateException("创世私钥派生地址 " + address + " 与配置的创世地址 " + configured + " 不一致");
        }

        Account account = new Account(address, CryptoUtils.encodePublicKey(publicKey),
                props.getGenesis().getBalance(), 0L, System.currentTimeMillis());
        fresh.getAccounts().put(address, account);

        if (generated) {
            log.warn("已自动生成创世密钥对，私钥保存在 {}，请立即备份该文件", keyFile.toAbsolutePath());
        }
    }

    private void initGenesisBlock(ChainState fresh) {
        String merkleRoot = MerkleUtils.computeMerkleRoot(Collections.emptyList());
        Block genesis = new Block();
        genesis.setHeight(0);
        genesis.setPreviousHash(Constants.ZERO_HASH);
        genesis.setMerkleRoot(merkleRoot);
        genesis.setTransactions(new ArrayList<>());
        genesis.setTimestamp(System.currentTimeMillis());
        genesis.setBlockNonce(0);
        genesis.setDifficulty(0);
        genesis.setHash(CryptoUtils.computeBlockHash(0, Constants.ZERO_HASH, merkleRoot,
                genesis.getTimestamp(), 0, 0));
        fresh.getBlocks().add(genesis);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private boolean isValidAddress(String address) {
        if (address == null || !address.startsWith(Constants.ADDRESS_PREFIX)) {
            return false;
        }
        String hex = address.substring(Constants.ADDRESS_PREFIX.length());
        return hex.length() == Constants.HASH_HEX_LENGTH && hex.matches("[0-9a-fA-F]+");
    }

    private ChainState deepCopy(ChainState source) {
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(source);
            return objectMapper.readValue(bytes, ChainState.class);
        } catch (IOException e) {
            throw new IllegalStateException("链副本复制失败", e);
        }
    }
}

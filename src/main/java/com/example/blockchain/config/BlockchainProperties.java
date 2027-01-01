package com.example.blockchain.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 区块链配置项绑定（前缀 blockchain）。
 */
@ConfigurationProperties(prefix = "blockchain")
public class BlockchainProperties {

    /** 链标识，纳入交易签名规范化串 */
    private String chainId = "blockchain-coin";

    /** PoW 难度：十六进制哈希前导 0 字符个数 */
    private int difficulty = 2;

    private Storage storage = new Storage();

    private Genesis genesis = new Genesis();

    public String getChainId() {
        return chainId;
    }

    public void setChainId(String chainId) {
        this.chainId = chainId;
    }

    public int getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(int difficulty) {
        this.difficulty = difficulty;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Genesis getGenesis() {
        return genesis;
    }

    public void setGenesis(Genesis genesis) {
        this.genesis = genesis;
    }

    public static class Storage {

        /** 单文件快照路径 */
        private String path = "data/blockchain-snapshot.json";

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    public static class Genesis {

        /** 创世地址（可选，用于校验派生地址） */
        private String address = "";

        /** 创世账户初始余额 */
        private long balance = 1_000_000L;

        public String getAddress() {
            return address;
        }

        public void setAddress(String address) {
            this.address = address;
        }

        public long getBalance() {
            return balance;
        }

        public void setBalance(long balance) {
            this.balance = balance;
        }
    }
}

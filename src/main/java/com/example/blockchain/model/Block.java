package com.example.blockchain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 区块模型。
 */
public class Block {

    /** 区块高度（创世块为 0） */
    private long height;

    /** 前一区块哈希（创世块为 64 个 0） */
    private String previousHash;

    /** Merkle 根（叶子为含签名的完整交易哈希） */
    private String merkleRoot;

    /** 打包交易列表 */
    private List<Transaction> transactions = new ArrayList<>();

    /** 时间戳（Unix 毫秒） */
    private long timestamp;

    /** PoW 随机数（不与账户/交易 nonce 重名） */
    private long blockNonce;

    /** 难度值（十六进制前导零字符数） */
    private int difficulty;

    /** 本区块哈希 */
    private String hash;

    public Block() {
    }

    public long getHeight() {
        return height;
    }

    public void setHeight(long height) {
        this.height = height;
    }

    public String getPreviousHash() {
        return previousHash;
    }

    public void setPreviousHash(String previousHash) {
        this.previousHash = previousHash;
    }

    public String getMerkleRoot() {
        return merkleRoot;
    }

    public void setMerkleRoot(String merkleRoot) {
        this.merkleRoot = merkleRoot;
    }

    public List<Transaction> getTransactions() {
        return transactions;
    }

    public void setTransactions(List<Transaction> transactions) {
        this.transactions = transactions;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getBlockNonce() {
        return blockNonce;
    }

    public void setBlockNonce(long blockNonce) {
        this.blockNonce = blockNonce;
    }

    public int getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(int difficulty) {
        this.difficulty = difficulty;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }
}

package com.example.blockchain.dto;

import com.example.blockchain.model.Block;

/**
 * 区块列表摘要（高度、哈希、时间戳、交易数等）。
 */
public class BlockSummaryResponse {

    private long height;
    private String hash;
    private String previousHash;
    private long timestamp;
    private int transactionCount;
    private long blockNonce;
    private int difficulty;

    public static BlockSummaryResponse from(Block b) {
        BlockSummaryResponse r = new BlockSummaryResponse();
        r.setHeight(b.getHeight());
        r.setHash(b.getHash());
        r.setPreviousHash(b.getPreviousHash());
        r.setTimestamp(b.getTimestamp());
        r.setTransactionCount(b.getTransactions() == null ? 0 : b.getTransactions().size());
        r.setBlockNonce(b.getBlockNonce());
        r.setDifficulty(b.getDifficulty());
        return r;
    }

    public long getHeight() {
        return height;
    }

    public void setHeight(long height) {
        this.height = height;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public String getPreviousHash() {
        return previousHash;
    }

    public void setPreviousHash(String previousHash) {
        this.previousHash = previousHash;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public int getTransactionCount() {
        return transactionCount;
    }

    public void setTransactionCount(int transactionCount) {
        this.transactionCount = transactionCount;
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
}

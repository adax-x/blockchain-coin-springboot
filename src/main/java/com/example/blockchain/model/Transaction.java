package com.example.blockchain.model;

/**
 * 交易模型。
 */
public class Transaction {

    /** 交易哈希 = SHA-256(规范化串 + signature)，含签名 */
    private String txId;

    /** 发送方地址 */
    private String from;

    /** 接收方地址 */
    private String to;

    /** 金额（正整数最小单位） */
    private long amount;

    /** 交易序列号（与发送方账户 nonce 一致） */
    private long nonce;

    /** 时间戳（Unix 毫秒） */
    private long timestamp;

    /** 发送方签名（Base64，SHA256withRSA） */
    private String signature;

    /** 交易状态 */
    private TransactionStatus status;

    /** 所在区块高度（未确认时为 null） */
    private Long blockHeight;

    /** 上链确认时间戳（未确认时为 null） */
    private Long confirmedAt;

    public Transaction() {
    }

    public String getTxId() {
        return txId;
    }

    public void setTxId(String txId) {
        this.txId = txId;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = amount;
    }

    public long getNonce() {
        return nonce;
    }

    public void setNonce(long nonce) {
        this.nonce = nonce;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public void setStatus(TransactionStatus status) {
        this.status = status;
    }

    public Long getBlockHeight() {
        return blockHeight;
    }

    public void setBlockHeight(Long blockHeight) {
        this.blockHeight = blockHeight;
    }

    public Long getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Long confirmedAt) {
        this.confirmedAt = confirmedAt;
    }
}

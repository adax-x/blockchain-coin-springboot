package com.example.blockchain.model;

/**
 * 账户模型。
 * <p>注意：私钥不属于服务端持久化字段，服务端只保存地址与公钥。</p>
 */
public class Account {

    /** 账户地址（公钥哈希 + 0x 前缀） */
    private String address;

    /** Base64 公钥（X.509） */
    private String publicKey;

    /** 余额（整数最小单位，避免浮点误差） */
    private long balance;

    /** 账户交易序列号（每笔合法交易自增） */
    private long nonce;

    /** 创建时间戳（Unix 毫秒） */
    private long createdAt;

    public Account() {
    }

    public Account(String address, String publicKey, long balance, long nonce, long createdAt) {
        this.address = address;
        this.publicKey = publicKey;
        this.balance = balance;
        this.nonce = nonce;
        this.createdAt = createdAt;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(String publicKey) {
        this.publicKey = publicKey;
    }

    public long getBalance() {
        return balance;
    }

    public void setBalance(long balance) {
        this.balance = balance;
    }

    public long getNonce() {
        return nonce;
    }

    public void setNonce(long nonce) {
        this.nonce = nonce;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}

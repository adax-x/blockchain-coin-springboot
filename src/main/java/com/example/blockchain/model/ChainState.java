package com.example.blockchain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 链整体状态（持久化快照的根对象）。
 * <p>区块列表、账户表、交易记录（含 PENDING 池）一并持久化。</p>
 */
public class ChainState {

    /** 区块链（创世块为索引 0） */
    private List<Block> blocks = new ArrayList<>();

    /** 账户表，key = 地址 */
    private Map<String, Account> accounts = new LinkedHashMap<>();

    /** 全部交易记录，key = txId（含 PENDING/CONFIRMED/FAILED） */
    private Map<String, Transaction> transactions = new LinkedHashMap<>();

    /** 待打包池，按入池顺序保存 txId */
    private List<String> pendingPool = new ArrayList<>();

    public ChainState() {
    }

    public List<Block> getBlocks() {
        return blocks;
    }

    public void setBlocks(List<Block> blocks) {
        this.blocks = blocks;
    }

    public Map<String, Account> getAccounts() {
        return accounts;
    }

    public void setAccounts(Map<String, Account> accounts) {
        this.accounts = accounts;
    }

    public Map<String, Transaction> getTransactions() {
        return transactions;
    }

    public void setTransactions(Map<String, Transaction> transactions) {
        this.transactions = transactions;
    }

    public List<String> getPendingPool() {
        return pendingPool;
    }

    public void setPendingPool(List<String> pendingPool) {
        this.pendingPool = pendingPool;
    }
}

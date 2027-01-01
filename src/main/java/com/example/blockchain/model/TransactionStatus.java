package com.example.blockchain.model;

/**
 * 交易状态机。
 * <ul>
 *   <li>{@link #PENDING}：已结算入池，等待打包；</li>
 *   <li>{@link #CONFIRMED}：已打包进区块并上链；</li>
 *   <li>{@link #FAILED}：已通过校验并结算，但入池/持久化前异常回滚（仅留痕）。</li>
 * </ul>
 */
public enum TransactionStatus {
    PENDING,
    CONFIRMED,
    FAILED
}

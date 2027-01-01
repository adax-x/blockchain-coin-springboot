package com.example.blockchain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 发起转账交易请求。客户端签名后提交。
 */
public class TransactionRequest {

    @NotBlank(message = "发送方地址不能为空")
    private String from;

    @NotBlank(message = "接收方地址不能为空")
    private String to;

    @NotNull(message = "金额不能为空")
    @Positive(message = "金额必须为正整数")
    private Long amount;

    @NotNull(message = "nonce 不能为空")
    @PositiveOrZero(message = "nonce 不能为负数")
    private Long nonce;

    @NotNull(message = "时间戳不能为空")
    @Positive(message = "时间戳必须为正数")
    private Long timestamp;

    @NotBlank(message = "签名不能为空")
    private String signature;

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

    public Long getAmount() {
        return amount;
    }

    public void setAmount(Long amount) {
        this.amount = amount;
    }

    public Long getNonce() {
        return nonce;
    }

    public void setNonce(Long nonce) {
        this.nonce = nonce;
    }

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }
}

package com.example.blockchain.controller;

import com.example.blockchain.common.Result;
import com.example.blockchain.dto.TransactionRequest;
import com.example.blockchain.model.Transaction;
import com.example.blockchain.service.LedgerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 交易接口。
 */
@Tag(name = "交易", description = "签名转账与交易查询")
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final LedgerService ledgerService;

    public TransactionController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 发起签名转账交易（提交规范化交易字段 + 签名） */
    @PostMapping
    public Result<Transaction> submit(@Valid @RequestBody TransactionRequest req) {
        return Result.ok(ledgerService.submitTransaction(
                req.getFrom(), req.getTo(), req.getAmount(), req.getNonce(), req.getTimestamp(), req.getSignature()));
    }

    /** 查询待打包交易池（仅 PENDING） */
    @GetMapping("/pending")
    public Result<List<Transaction>> pending() {
        return Result.ok(ledgerService.listPending());
    }

    /** 按 ID 查询交易（含状态、区块高度、确认时间） */
    @GetMapping("/{txId}")
    public Result<Transaction> get(@PathVariable String txId) {
        return Result.ok(ledgerService.getTransaction(txId));
    }

    /** 查询某地址历史交易，可按状态过滤 */
    @GetMapping
    public Result<List<Transaction>> list(@RequestParam(required = false) String address,
                                          @RequestParam(required = false) String status) {
        return Result.ok(ledgerService.listTransactions(address, status));
    }
}

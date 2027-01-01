package com.example.blockchain.controller;

import com.example.blockchain.common.Result;
import com.example.blockchain.dto.AccountCreateResponse;
import com.example.blockchain.model.Account;
import com.example.blockchain.service.LedgerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 账户接口。
 */
@Tag(name = "账户", description = "账户注册与查询")
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final LedgerService ledgerService;

    public AccountController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 注册账户，返回地址、公钥、私钥（仅此一次）、初始余额 */
    @PostMapping
    public Result<AccountCreateResponse> create() {
        return Result.ok(ledgerService.createAccount());
    }

    /** 查询账户信息与余额（不返回私钥） */
    @GetMapping("/{address}")
    public Result<Account> get(@PathVariable String address) {
        return Result.ok(ledgerService.getAccount(address));
    }

    /** 查询全部账户 */
    @GetMapping
    public Result<List<Account>> list() {
        return Result.ok(ledgerService.getAllAccounts());
    }
}

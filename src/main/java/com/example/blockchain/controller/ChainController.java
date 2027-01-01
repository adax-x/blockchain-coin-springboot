package com.example.blockchain.controller;

import com.example.blockchain.common.Result;
import com.example.blockchain.dto.ValidationResult;
import com.example.blockchain.service.LedgerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 链接口。
 */
@Tag(name = "链", description = "链完整性校验与篡改演示")
@RestController
@RequestMapping("/api/v1/chain")
public class ChainController {

    private final LedgerService ledgerService;

    public ChainController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 校验全链完整性，返回结果与出错位置 */
    @GetMapping("/validate")
    public Result<ValidationResult> validate() {
        return Result.ok(ledgerService.validateChain());
    }

    /** 篡改演示（仅 demo/test profile）：改内存副本并返回校验结果，随后自动恢复 */
    @PostMapping("/tamper-demo")
    public Result<ValidationResult> tamperDemo() {
        return Result.ok(ledgerService.tamperDemo());
    }
}

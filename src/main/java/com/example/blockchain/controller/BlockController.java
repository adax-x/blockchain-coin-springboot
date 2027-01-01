package com.example.blockchain.controller;

import com.example.blockchain.common.Result;
import com.example.blockchain.dto.BlockSummaryResponse;
import com.example.blockchain.model.Block;
import com.example.blockchain.service.LedgerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 区块接口。
 */
@Tag(name = "区块", description = "PoW 出块与区块查询")
@RestController
@RequestMapping("/api/v1/blocks")
public class BlockController {

    private final LedgerService ledgerService;

    public BlockController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /** 从交易池打包并 PoW 出块（空池拒绝） */
    @PostMapping("/mine")
    public Result<Block> mine() {
        return Result.ok(ledgerService.mineBlock());
    }

    /** 查询区块列表（高度、哈希、时间戳、交易数） */
    @GetMapping
    public Result<List<BlockSummaryResponse>> list() {
        return Result.ok(ledgerService.listBlocks());
    }

    /** 查询指定高度区块详情 */
    @GetMapping("/{height}")
    public Result<Block> get(@PathVariable long height) {
        return Result.ok(ledgerService.getBlock(height));
    }
}

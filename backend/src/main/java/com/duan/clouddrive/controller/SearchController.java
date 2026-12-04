package com.duan.clouddrive.controller;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.Result;
import com.duan.clouddrive.service.TagService;
import com.duan.clouddrive.vo.FileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "检索")
@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchController {

    private final TagService tagService;

    @Operation(summary = "多条件检索文件（名称/类型/创建时间/大小/标签）")
    @GetMapping
    public Result<PageResult<FileVO>> search(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String category,
                                             @RequestParam(required = false) String startTime,
                                             @RequestParam(required = false) String endTime,
                                             @RequestParam(required = false) Long sizeMin,
                                             @RequestParam(required = false) Long sizeMax,
                                             @RequestParam(required = false) Long tagId,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        return Result.success(tagService.search(keyword, type, category, startTime, endTime,
                sizeMin, sizeMax, tagId, page, size));
    }
}

package com.shortdrama.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;

import com.shortdrama.common.Result;
import com.shortdrama.dto.CreateDramaRequest;
import com.shortdrama.service.DramaService;
import com.shortdrama.entity.AppDrama;

@RestController
@RequestMapping("/drama")
public class DramaController {
    @Autowired
    private DramaService dramaService;

    @GetMapping("/list")
    public Result<List<AppDrama>> getDramaList() {
        return Result.success(dramaService.getDramaList());
    }

    @PostMapping("/create")
    public Result<Void> createDrama(@Validated @RequestBody CreateDramaRequest request) {
        dramaService.createDrama(request);
        return Result.success();
    }

    @GetMapping("/{id}")
    public Result<AppDrama> getDramaDetail(@PathVariable Long id) {
        return Result.success(dramaService.getDramaDetail(id));
    }

}
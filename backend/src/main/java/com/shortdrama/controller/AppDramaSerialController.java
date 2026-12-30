package com.shortdrama.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.shortdrama.common.Result;
import com.shortdrama.entity.AppDramaSerial;
import com.shortdrama.service.AppDramaSerialService;

@RestController
@RequestMapping("/drama-service/list")
public class AppDramaSerialController {
    @Autowired
    private AppDramaSerialService appDramaSerialService;

    @GetMapping("/{dramaId}")
    public Result<List<AppDramaSerial>> getDramaSerialList(@PathVariable("dramaId") Long dramaId) {
        return Result.success(appDramaSerialService.getDramaSerialList(dramaId));
    }

    @PostMapping("addDramaSerial")
    public Result<Void> insertDramaSerial(@RequestBody AppDramaSerial body) {
        System.out.println("查看传参" + body);
        appDramaSerialService.insertDramaSerial(body);
        return Result.success();
    }
}

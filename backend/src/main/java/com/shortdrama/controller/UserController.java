package com.shortdrama.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.common.Result;
import com.shortdrama.entity.AppUsers;
import com.shortdrama.mapper.AppUsersMapper;

@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private AppUsersMapper appUsersMapper;

    @GetMapping("/list")
    public Result<List<AppUsers>> getUserList() {
        List<AppUsers> list = appUsersMapper.selectList(
                new LambdaQueryWrapper<AppUsers>().orderByAsc(AppUsers::getId));
        return Result.success(list);
    }
}

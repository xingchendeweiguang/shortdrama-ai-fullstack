package com.shortdrama.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shortdrama.service.OrderService;
import com.shortdrama.common.Result;
import com.shortdrama.entity.AppOrderInfo;
import java.util.List;

@RestController
@RequestMapping("/order")
public class OrderController {
    @Autowired
    private OrderService orderService;

    @GetMapping("/list")
    public Result<List<AppOrderInfo>> getOrderList() {
        return Result.success(orderService.getOrderList());
    }

    @PostMapping("/{orderNo}/refund")
    public Result<Void> returnMoney(@PathVariable String orderNo) {
        orderService.refundOrder(orderNo);
        return Result.success();
    }
}

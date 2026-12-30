package com.shortdrama.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.RequestBody;
import com.shortdrama.service.RefundTicketService;

import com.shortdrama.common.Result;
import com.shortdrama.entity.AppRefundTicket;
import java.util.List;

@RestController
@RequestMapping("/refund_ticket")
public class RefundTicketController {
    @Autowired
    private RefundTicketService refundTicketService;

    @PostMapping("/List")
    public Result<List<AppRefundTicket>> getRefundTicket(@RequestBody AppRefundTicket request) {
        return Result.success(refundTicketService.getRefundList(request));
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approveOrder(@PathVariable Long id, Authentication authentication) {
        String reviewer = authentication.getName();
        refundTicketService.approve(id, reviewer);
        return Result.success();
    }

    @PostMapping("/{id}/reject")
    public Result<String> rejectOrder(@PathVariable Long id, Authentication authentication) {
        String reviewer = authentication.getName();
        return Result.success(refundTicketService.reject(id, reviewer));
    }
}

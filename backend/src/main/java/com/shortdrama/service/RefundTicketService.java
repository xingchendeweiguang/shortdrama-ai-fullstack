package com.shortdrama.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.shortdrama.mapper.AppOrderInfoMapper;
import com.shortdrama.mapper.AppRefundTicketMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.shortdrama.entity.AppOrderInfo;
import com.shortdrama.entity.AppRefundTicket;
import com.shortdrama.exception.BusinessException;

@Service
public class RefundTicketService {
    @Autowired
    private AppRefundTicketMapper appRefundTicketMapper;

    @Autowired
    private AppOrderInfoMapper appOrderInfoMapper;

    @Autowired
    private OrderService orderService;

    public List<AppRefundTicket> getRefundList(AppRefundTicket request) {
        if (request == null)
            request = new AppRefundTicket();
        String ticketNo = request.getTicketNo();
        String orderNo = request.getOrderNo();
        Long userId = request.getUserId();
        String status = request.getStatus();
        String reviewer = request.getReviewer();

        LambdaQueryWrapper<AppRefundTicket> wrapper = new LambdaQueryWrapper<AppRefundTicket>()
                .like(StringUtils.hasText(ticketNo), AppRefundTicket::getTicketNo, ticketNo)
                .like(StringUtils.hasText(orderNo), AppRefundTicket::getOrderNo, orderNo)
                .eq(userId != null, AppRefundTicket::getUserId, userId)
                .eq(StringUtils.hasText(status), AppRefundTicket::getStatus, status)
                .like(StringUtils.hasText(reviewer), AppRefundTicket::getReviewer, reviewer)
                .orderByDesc(AppRefundTicket::getCreatedAt);
        List<AppRefundTicket> result = appRefundTicketMapper
                .selectList(wrapper);

        return result;
    }

    @Transactional
    public void approve(Long ticketId, String reviewer) {
        commonWays(ticketId);
        LambdaUpdateWrapper<AppRefundTicket> wrapper = new LambdaUpdateWrapper<AppRefundTicket>()
                .eq(AppRefundTicket::getStatus, "PENDING").eq(AppRefundTicket::getId, ticketId)
                .set(AppRefundTicket::getStatus, "APPROVED").set(AppRefundTicket::getReviewer, reviewer);
        int rows = appRefundTicketMapper.update(null, wrapper);
        if (rows == 0) {
            throw new BusinessException(409, "订单已驳回,请勿重复操作");
        }
        AppRefundTicket result = appRefundTicketMapper.selectById(ticketId);
        orderService.refundOrder(result.getOrderNo());

    }

    public String reject(Long ticketId, String reviewer) {
        commonWays(ticketId);
        int rows = appRefundTicketMapper.update(null, new LambdaUpdateWrapper<AppRefundTicket>()
                .eq(AppRefundTicket::getStatus, "PENDING").eq(AppRefundTicket::getId, ticketId)
                .set(AppRefundTicket::getStatus, "REJECTED").set(AppRefundTicket::getReviewer, reviewer));
        if (rows == 1) {
            return "请求已驳回";
        } else {
            throw new BusinessException(409, "订单已驳回,请勿重复操作");
        }
    }

    public void commonWays(Long ticketId) {
        if (ticketId == null) {
            throw new BusinessException(404, "没有顶订单信息");
        }
        AppRefundTicket result = appRefundTicketMapper.selectById(ticketId);
        if (result == null) {
            throw new BusinessException(404, "查询" + ticketId + "订单信息失败");
        }
    }

    public AppRefundTicket createTicketOrder(String orderNo, String reason) {
        if (!StringUtils.hasText(orderNo)) {
            throw new BusinessException(404, "订单不存在：" + orderNo);
        }
        AppOrderInfo orderInfo = appOrderInfoMapper
                .selectOne(new LambdaQueryWrapper<AppOrderInfo>().eq(AppOrderInfo::getOrderNo, orderNo));
        if (orderInfo == null) {
            throw new BusinessException(404, "订单不存在：" + orderNo);
        }
        if (Objects.equals(0, orderInfo.getOrderStatus())) {
            throw new BusinessException(404, "订单" + orderNo + "未支付，无法申请退款");
        }
        if (Objects.equals(true, orderInfo.getRefundStatus())) {
            throw new BusinessException(400, "该订单已退款，请勿重复申请");
        }
        Long pendingCount = appRefundTicketMapper.selectCount(new LambdaQueryWrapper<AppRefundTicket>()
                .eq(AppRefundTicket::getOrderNo, orderNo).eq(AppRefundTicket::getStatus, "PENDING"));

        if (pendingCount > 0) {
            throw new BusinessException(400, "该订单已有待审批的退款工单，请勿重复提交");
        }

        boolean needRisk = orderInfo.getOrderAmount() != null
                && orderInfo.getOrderAmount().compareTo(new BigDecimal("50")) > 0;

        AppRefundTicket newOrder = new AppRefundTicket();
        newOrder.setTicketNo("TK" + System.currentTimeMillis());
        newOrder.setOrderNo(orderNo);
        newOrder.setUserId(orderInfo.getUserId());
        newOrder.setNeedRiskReview(needRisk);
        newOrder.setOrderAmount(orderInfo.getOrderAmount());
        newOrder.setCurrency(orderInfo.getCurrency());
        newOrder.setReason(StringUtils.hasText(reason) ? reason : "用户申请退款");
        newOrder.setStatus("PENDING");
        appRefundTicketMapper.insert(newOrder);
        return newOrder;
    }

}

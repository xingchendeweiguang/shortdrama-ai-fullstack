package com.shortdrama.service;

import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shortdrama.mapper.AppOrderInfoMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.shortdrama.entity.AppOrderInfo;
import com.shortdrama.mapper.AppUsersMapper;
import com.shortdrama.exception.BusinessException;
import com.shortdrama.entity.AppUsers;

@Service
public class OrderService {
    @Autowired
    private AppOrderInfoMapper appOrderInfoMapper;

    @Autowired
    private AppUsersMapper appUsersMapper;

    public List<AppOrderInfo> getOrderList() {
        return appOrderInfoMapper
                .selectList(new LambdaQueryWrapper<AppOrderInfo>().orderByDesc(AppOrderInfo::getCreatedAt));
    }

    @Transactional
    public void refundOrder(String orderNo) {
        AppOrderInfo result = appOrderInfoMapper
                .selectOne(new LambdaQueryWrapper<AppOrderInfo>().eq(AppOrderInfo::getOrderNo, orderNo));
        if (result == null)
            throw new BusinessException(404, "订单不存在");
        if (Objects.equals(0, result.getOrderStatus())) {
            throw new BusinessException(400, "该订单未支付");
        }
        if (Objects.equals(true, result.getRefundStatus())) {
            throw new BusinessException(400, "该订单已退款");
        }

        Long orderId = result.getId();
        LambdaUpdateWrapper<AppOrderInfo> wrapper = new LambdaUpdateWrapper<AppOrderInfo>().eq(AppOrderInfo::getId,
                orderId).eq(AppOrderInfo::getRefundStatus, false).set(AppOrderInfo::getRefundStatus, true);
        if (Objects.equals("SUBSCRIPTION", result.getOrderType())) {
            wrapper.set(AppOrderInfo::getUnsubscriptionStatus, true);
        }

        int rows = appOrderInfoMapper.update(null, wrapper);
        if (rows == 0) {
            throw new BusinessException(409, "该订单正在退款或已退款，请勿重复操作");
        }
        AppUsers userInfo = appUsersMapper.selectById(result.getUserId());
        if (userInfo == null) {
            throw new BusinessException(400, "用户不存在");
        }
        if (result.getCoinAmount() != null && result.getCoinAmount() > 0L) {
            long currentCoin = userInfo.getBalanceCoin() == null ? 0L : userInfo.getBalanceCoin();
            long newBalance = Math.max(0L, currentCoin - result.getCoinAmount());
            userInfo.setBalanceCoin(newBalance);
            appUsersMapper.updateById(userInfo);
        } else if (Objects.equals("SUBSCRIPTION", result.getOrderType())) {
            userInfo.setMemberType("NONE");
            appUsersMapper.updateById(userInfo);
        }
    }

}

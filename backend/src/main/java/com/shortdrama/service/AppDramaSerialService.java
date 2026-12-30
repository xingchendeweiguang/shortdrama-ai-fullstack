package com.shortdrama.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.entity.AppDramaSerial;
import com.shortdrama.mapper.AppDramaSerialMapper;

@Service
public class AppDramaSerialService {
    @Autowired
    private AppDramaSerialMapper appDramaSerialMapper;

    public List<AppDramaSerial> getDramaSerialList(Long dramaId) {
        System.out.println("123");
        List<AppDramaSerial> result = appDramaSerialMapper
                .selectList(new LambdaQueryWrapper<AppDramaSerial>().eq(AppDramaSerial::getDramaId, dramaId)
                        .orderByAsc(AppDramaSerial::getSerialNumber));
        System.out.println("返回数据" + result);
        return result;
    }

    public void insertDramaSerial(AppDramaSerial request) {
        AppDramaSerial insertData = new AppDramaSerial();
        insertData.setDramaId(request.getDramaId());
        insertData.setSerialNumber(request.getSerialNumber());
        insertData.setTitle(request.getTitle());
        insertData.setSerialUrl(request.getSerialUrl());
        insertData.setPriceCoin(request.getPriceCoin());
        insertData.setIsFree(request.getIsFree());
        insertData.setVideoSeconds(request.getVideoSeconds());
        System.out.println("查看传参" + insertData);
        appDramaSerialMapper.insert(insertData);
        System.out.println("新增完成");
    }
}

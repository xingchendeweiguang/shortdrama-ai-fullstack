package com.shortdrama.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.shortdrama.mapper.AppUsersMapper;
import com.shortdrama.util.JwtUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shortdrama.dto.AuthRequest;
import com.shortdrama.entity.AppUsers;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Service
public class AuthService {
    @Autowired
    private AppUsersMapper appUsersMapper;

    @Autowired
    private JwtUtil jwtUtil;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public void registerUser(AuthRequest request) {
        AppUsers userInfo = new AppUsers();
        userInfo.setRole("USER");
        userInfo.setPassword(passwordEncoder.encode(request.getPassword()));
        userInfo.setUsername(request.getUsername());
        AppUsers result = selectUser(request);
        if (result == null) {
            appUsersMapper.insert(userInfo);
            return;
        }
        // 有的话抛错已存在用户
        throw new RuntimeException("用户已存在");
    }

    public AppUsers selectUser(AuthRequest request) {
        String username = request.getUsername();
        AppUsers result = appUsersMapper
                .selectOne(new LambdaQueryWrapper<AppUsers>().eq(AppUsers::getUsername, username));
        return result;
    }

    public String loginUser(AuthRequest request) {
        AppUsers result = selectUser(request);
        if (result == null) {
            throw new RuntimeException("请先注册");
        }
        if (!passwordEncoder.matches(request.getPassword(), result.getPassword())) {
            throw new RuntimeException("密码错误");
        }
        return jwtUtil.generateToken(result.getId(), result.getRole());
    }

}

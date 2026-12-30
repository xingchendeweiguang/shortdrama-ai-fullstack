-- ============================================================
-- Outbound Short Drama API - 核心业务表初始化脚本
-- 对齐出海短剧真实业务模型（脱敏精简版）：
--   1. app_users         用户表（双金币 + 会员 + 角色）
--   2. app_drama         短剧主表
--   3. app_drama_serial  分集表
--   4. app_order_info    充值与订阅订单表（多渠道 + 退款/退订状态）
-- ============================================================

CREATE DATABASE IF NOT EXISTS shortdrama_learn
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE shortdrama_learn;

-- 1. 用户表
CREATE TABLE IF NOT EXISTS app_users (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    username      VARCHAR(64)  NOT NULL COMMENT '登录用户名',
    password      VARCHAR(128) NOT NULL COMMENT '登录密码（后续切 BCrypt 密文）',
    email         VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER' COMMENT '角色：ADMIN / USER',
    balance_coin  BIGINT       NOT NULL DEFAULT 0 COMMENT '充值金币余额',
    balance_bonus BIGINT       NOT NULL DEFAULT 0 COMMENT '赠送金币余额',
    member_type   VARCHAR(32)  NOT NULL DEFAULT 'NONE' COMMENT '会员类型：NONE / WEEKLY / MONTHLY / YEARLY',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 2. 短剧主表
CREATE TABLE IF NOT EXISTS app_drama (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    title          VARCHAR(200) NOT NULL COMMENT '英文/展示标题',
    chinese_title  VARCHAR(200) DEFAULT NULL COMMENT '中文标题',
    category       VARCHAR(64)  NOT NULL DEFAULT 'Romance' COMMENT '题材分类',
    cover_url      VARCHAR(500) DEFAULT NULL COMMENT '封面图URL',
    description    TEXT         COMMENT '剧情简介（供前端展示与AI客服RAG检索）',
    total_episodes INT          NOT NULL DEFAULT 0 COMMENT '总集数',
    weight         INT          NOT NULL DEFAULT 0 COMMENT '排序权重（越大越靠前）',
    enable         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否上架：1上架 0下架',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_enable_weight (enable, weight DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='短剧主表';

-- 3. 分集表
CREATE TABLE IF NOT EXISTS app_drama_serial (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    drama_id      BIGINT       NOT NULL COMMENT '所属短剧ID',
    serial_number INT          NOT NULL COMMENT '第几集（从1开始）',
    title         VARCHAR(200) NOT NULL COMMENT '分集标题',
    serial_url    VARCHAR(500) DEFAULT NULL COMMENT '视频播放地址',
    video_seconds INT          NOT NULL DEFAULT 90 COMMENT '视频时长（秒）',
    is_free       TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否免费：1免费 0收费',
    price_coin    INT          NOT NULL DEFAULT 0 COMMENT '解锁所需金币',
    likes         BIGINT       NOT NULL DEFAULT 0 COMMENT '点赞数',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_drama_serial (drama_id, serial_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='短剧分集表';

-- 4. 充值与订阅订单表
CREATE TABLE IF NOT EXISTS app_order_info (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    order_no              VARCHAR(64)    NOT NULL COMMENT '业务订单号',
    user_id               BIGINT         NOT NULL COMMENT '用户ID',
    order_channel         VARCHAR(32)    NOT NULL COMMENT '支付渠道：apple_pay / google_pay / stripe / paypal',
    order_type            VARCHAR(32)    NOT NULL DEFAULT 'COIN' COMMENT '订单类型：COIN充值 / SUBSCRIPTION订阅',
    order_amount          DECIMAL(10, 2) NOT NULL COMMENT '实付金额',
    currency              VARCHAR(16)    NOT NULL DEFAULT 'USD' COMMENT '币种',
    coin_amount           BIGINT         NOT NULL DEFAULT 0 COMMENT '对应到账金币数',
    order_status          TINYINT        NOT NULL DEFAULT 0 COMMENT '支付状态：0未付款 1已付款',
    refund_status         TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否已退款：0否 1是',
    unsubscription_status TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否已取消订阅：0否 1是',
    created_at            DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
    updated_at            DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_user_status_ctime (user_id, order_status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='充值与订阅订单表';

-- 5. 退款审批工单表（AI客服 HITL 人工审批闭环）
CREATE TABLE IF NOT EXISTS app_refund_ticket (
    id               BIGINT         NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    ticket_no        VARCHAR(64)    NOT NULL COMMENT '工单号（全局唯一）',
    order_no         VARCHAR(64)    NOT NULL COMMENT '关联订单号',
    user_id          BIGINT         NOT NULL COMMENT '所属用户ID',
    order_amount     DECIMAL(10, 2) NOT NULL COMMENT '订单实付金额',
    currency         VARCHAR(16)    NOT NULL DEFAULT 'USD' COMMENT '币种',
    reason           VARCHAR(500)   NOT NULL COMMENT '用户申请退款原因',
    need_risk_review TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否超50美元需风控复核：0否 1是',
    status           VARCHAR(32)    NOT NULL DEFAULT 'PENDING' COMMENT '工单状态：PENDING待审 / APPROVED已通过 / REJECTED已驳回',
    reviewer         VARCHAR(64)    DEFAULT NULL COMMENT '审批管理员用户名',
    created_at       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ticket_no (ticket_no),
    KEY idx_order_status (order_no, status),
    KEY idx_status_ctime (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='退款审批工单表';

-- ============================================================
-- 初始测试数据（模拟真实出海短剧场景）
-- ============================================================

-- 用户数据（管理员 + 2 位海外用户）
INSERT IGNORE INTO app_users (id, username, password, email, role, balance_coin, balance_bonus, member_type) VALUES
(1, 'admin', '123456', 'admin@shortdrama.io', 'ADMIN', 9999, 0, 'YEARLY'),
(2, 'alice', '123456', 'alice.us@gmail.com',  'USER',  120,  50, 'WEEKLY'),
(3, 'bob',   '123456', 'bob.uk@gmail.com',    'USER',  0,    20, 'NONE');

-- 短剧数据（3 部典型出海爆款题材）
INSERT IGNORE INTO app_drama (id, title, chinese_title, category, cover_url, description, total_episodes, weight, enable) VALUES
(1, 'The Billionaire''s Secret Wife', '霸总的秘密娇妻', 'Romance', 'https://cdn.example.com/covers/drama1.jpg',
 'After a contract marriage with a cold CEO, Claire discovers he has been protecting her for five years.', 80, 100, 1),
(2, 'Reborn as the Alpha''s Luna', '重生狼王新娘', 'Werewolf', 'https://cdn.example.com/covers/drama2.jpg',
 'Betrayed by her pack in her past life, Elena wakes up three years earlier and vows to reclaim her destiny.', 65, 90, 1),
(3, 'Return of the Hidden Heir', '龙王归来', 'Revenge', 'https://cdn.example.com/covers/drama3.jpg',
 'Mocked as a broke deliveryman by his in-laws, Ethan reveals his true identity as the heir to a global empire.', 90, 80, 1);

-- 分集数据（前 2 集免费，第 3 集起扣金币解锁）
INSERT IGNORE INTO app_drama_serial (drama_id, serial_number, title, serial_url, video_seconds, is_free, price_coin, likes) VALUES
(1, 1, 'Episode 1: The Wedding Contract',  'https://cdn.example.com/videos/d1_e1.m3u8', 92,  1, 0,  15200),
(1, 2, 'Episode 2: A Dangerous Promise', 'https://cdn.example.com/videos/d1_e2.m3u8', 88,  1, 0,  12400),
(1, 3, 'Episode 3: The Secret Revealed', 'https://cdn.example.com/videos/d1_e3.m3u8', 95,  0, 30, 9800),
(2, 1, 'Episode 1: Betrayal at Midnight','https://cdn.example.com/videos/d2_e1.m3u8', 90,  1, 0,  11300),
(2, 2, 'Episode 2: Second Chance',       'https://cdn.example.com/videos/d2_e2.m3u8', 85,  1, 0,  8900),
(2, 3, 'Episode 3: The Alpha''s Warning','https://cdn.example.com/videos/d2_e3.m3u8', 94,  0, 35, 7600),
(3, 1, 'Episode 1: The Humiliation',     'https://cdn.example.com/videos/d3_e1.m3u8', 96,  1, 0,  18500),
(3, 2, 'Episode 2: One Phone Call',      'https://cdn.example.com/videos/d3_e2.m3u8', 91,  0, 30, 14100);

-- 订单数据（覆盖已付款/未付款/已退款/已取消订阅，后续给 AI 客服 Agent 实测查单用）
INSERT IGNORE INTO app_order_info
(order_no, user_id, order_channel, order_type, order_amount, currency, coin_amount, order_status, refund_status, unsubscription_status, created_at) VALUES
('ORD202612100001', 2, 'apple_pay',  'COIN',         9.99,  'USD', 1000, 1, 0, 0, '2026-12-10 14:20:00'),
('ORD202612110002', 2, 'apple_pay',  'SUBSCRIPTION', 19.99, 'USD', 0,    1, 0, 0, '2026-12-11 09:15:00'),
('ORD202612120003', 2, 'stripe',     'COIN',         4.99,  'USD', 500,  1, 1, 0, '2026-12-12 18:30:00'),
('ORD202612120004', 3, 'google_pay', 'COIN',         9.99,  'USD', 1000, 0, 0, 0, '2026-12-12 20:05:00'),
('ORD202612130005', 3, 'paypal',     'SUBSCRIPTION', 19.99, 'USD', 0,    1, 0, 1, '2026-12-13 08:40:00');

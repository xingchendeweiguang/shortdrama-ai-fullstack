-- ============================================================
-- 出海短剧测试数据补充脚本：用户钱包 + 多渠道充值/订阅订单
-- 所有测试账号统一密码：123456（BCrypt 加密，可直接登录）
-- ============================================================

USE shortdrama_learn;

-- 清理之前测试残留的空用户名脏数据
DELETE FROM app_users WHERE username = '';

-- 1. 补充出海测试用户（保留已有用户，按主键幂等插入）
INSERT INTO app_users (id, username, password, email, role, balance_coin, balance_bonus, member_type) VALUES
(1,  'admin',  '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'admin@shortdrama.io',    'ADMIN', 9999, 0,   'YEARLY'),
(2,  'alice',  '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'alice.us@gmail.com',     'USER',  1200, 50,  'WEEKLY'),
(3,  'bob',    '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'bob.uk@gmail.com',       'USER',  500,  20,  'MONTHLY'),
(4,  'chloe',  '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'chloe.ca@outlook.com',   'USER',  3200, 100, 'YEARLY'),
(7,  'david',  '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'david.au@gmail.com',     'USER',  80,   0,   'NONE'),
(8,  'emma',   '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'emma.sg@icloud.com',     'USER',  2000, 150, 'MONTHLY'),
(9,  'lucas',  '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'lucas.de@proton.me',     'USER',  0,    30,  'NONE'),
(10, 'sophia', '$2a$10$H2Vih7WQJ.rSsT026UCmou4dSjLaFhqV1ktiKOIw37SX7ZwfZAFd.', 'sophia.ny@gmail.com',    'USER',  1500, 60,  'WEEKLY')
ON DUPLICATE KEY UPDATE
    balance_coin  = VALUES(balance_coin),
    balance_bonus = VALUES(balance_bonus),
    member_type   = VALUES(member_type);

-- 2. 补充多渠道、多状态订单（覆盖：正常扣金币、防扣成负数边界、订阅单、未付款、已退款）
INSERT IGNORE INTO app_order_info
(order_no, user_id, order_channel, order_type, order_amount, currency, coin_amount, order_status, refund_status, unsubscription_status, created_at) VALUES
('ORD202612130006', 4,  'apple_pay',  'COIN',         19.99, 'USD', 2000, 1, 0, 0, '2026-12-13 10:15:00'),
('ORD202612130007', 4,  'stripe',     'SUBSCRIPTION', 49.99, 'USD', 0,    1, 0, 0, '2026-12-13 11:20:00'),
('ORD202612130008', 7,  'google_pay', 'COIN',         4.99,  'USD', 500,  1, 0, 0, '2026-12-13 14:05:00'),
('ORD202612130009', 8,  'paypal',     'COIN',         9.99,  'USD', 1000, 1, 0, 0, '2026-12-13 16:40:00'),
('ORD202612140010', 8,  'apple_pay',  'SUBSCRIPTION', 19.99, 'USD', 0,    1, 0, 1, '2026-12-14 08:30:00'),
('ORD202612140011', 9,  'stripe',     'COIN',         2.99,  'USD', 300,  0, 0, 0, '2026-12-14 09:45:00'),
('ORD202612140012', 10, 'google_pay', 'COIN',         14.99, 'USD', 1500, 1, 0, 0, '2026-12-14 11:10:00'),
('ORD202612140013', 2,  'paypal',     'COIN',         4.99,  'USD', 500,  1, 0, 0, '2026-12-14 13:25:00'),
('ORD202612140014', 3,  'apple_pay',  'COIN',         4.99,  'USD', 500,  1, 0, 0, '2026-12-14 15:00:00');

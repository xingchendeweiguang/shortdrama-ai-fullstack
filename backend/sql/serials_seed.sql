-- 为全部 8 部出海短剧补充真实可播放的免费开源 MP4 分集数据（每部 5 集，共 40 集）
USE shortdrama_learn;

DELETE FROM app_drama_serial;

INSERT INTO app_drama_serial (drama_id, serial_number, title, serial_url, video_seconds, is_free, price_coin, likes) VALUES
-- Drama 1: The Billionaire's Secret Wife
(1, 1, 'Episode 1: The Wedding Contract',   'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   92,  1, 0,  15200),
(1, 2, 'Episode 2: A Dangerous Promise',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  88,  1, 0,  12400),
(1, 3, 'Episode 3: The Secret Revealed',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      95,  0, 30, 9800),
(1, 4, 'Episode 4: Midnight Confrontation','https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4',91,  0, 30, 8600),
(1, 5, 'Episode 5: Who Really Saved Her', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',98,  0, 40, 11200),

-- Drama 2: Reborn as the Alpha's Luna
(2, 1, 'Episode 1: Betrayal at Midnight', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  90,  1, 0,  11300),
(2, 2, 'Episode 2: Second Chance',        'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      85,  1, 0,  8900),
(2, 3, 'Episode 3: The Alpha''s Warning', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 94,  0, 35, 7600),
(2, 4, 'Episode 4: Blood Moon Oath',      'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   96,  0, 35, 9200),
(2, 5, 'Episode 5: Claiming the Throne',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',102, 0, 45, 10500),

-- Drama 3: Return of the Hidden Heir
(3, 1, 'Episode 1: The Humiliation',      'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 96,  1, 0,  18500),
(3, 2, 'Episode 2: One Phone Call',       'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   91,  1, 0,  14100),
(3, 3, 'Episode 3: Ten Billion Wire',     'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',89,  0, 30, 13400),
(3, 4, 'Episode 4: The Banquet Shock',    'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  93,  0, 30, 12100),
(3, 5, 'Episode 5: Kneel Before the Heir','https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      97,  0, 40, 16800),

-- Drama 4: Fated to My Cold Boss
(4, 1, 'Episode 1: Coffee on His Suit',   'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      86,  1, 0,  9400),
(4, 2, 'Episode 2: Sign This Agreement',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   90,  1, 0,  8100),
(4, 3, 'Episode 3: Moving Into Penthouse','https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  94,  0, 30, 7500),
(4, 4, 'Episode 4: Jealous at the Gala',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 92,  0, 30, 6900),
(4, 5, 'Episode 5: Fake Wife, Real Kiss', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',95,  0, 35, 10200),

-- Drama 5: The Cursed Alpha Prince
(5, 1, 'Episode 1: Exiled From the Pack', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',91,  1, 0,  8700),
(5, 2, 'Episode 2: The Silver Wolf',      'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  88,  1, 0,  7900),
(5, 3, 'Episode 3: Breaking the Seal',    'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   93,  0, 35, 7200),
(5, 4, 'Episode 4: Hunters in the Mist',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      96,  0, 35, 6800),
(5, 5, 'Episode 5: Mate Bond Awakened',   'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 99,  0, 40, 9500),

-- Drama 6: Mafia King's Runaway Bride
(6, 1, 'Episode 1: Escape in a Gown',     'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   94,  1, 0,  13200),
(6, 2, 'Episode 2: Wrong Hideout',        'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 89,  1, 0,  11800),
(6, 3, 'Episode 3: Don''s Protection',    'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',92,  0, 35, 10400),
(6, 4, 'Episode 4: Ambush at the Docks',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  97,  0, 35, 9900),
(6, 5, 'Episode 5: Vow of Vengeance',     'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      101, 0, 45, 12600),

-- Drama 7: Divorced Heiress Strikes Back
(7, 1, 'Episode 1: Divorce Papers',       'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  90,  1, 0,  16400),
(7, 2, 'Episode 2: Taking Back the Ring', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      87,  1, 0,  14900),
(7, 3, 'Episode 3: Chairwoman Arrives',   'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   95,  0, 30, 14200),
(7, 4, 'Episode 4: Canceling Their Deal', 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 92,  0, 30, 13100),
(7, 5, 'Episode 5: Regret Too Late',      'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',98,  0, 40, 17300),

-- Drama 8: Secret Baby for the CEO
(8, 1, 'Episode 1: Five Years Later',     'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4',      88,  1, 0,  10800),
(8, 2, 'Episode 2: Airport Encounter',    'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4',91,  1, 0,  9600),
(8, 3, 'Episode 3: Mini Version of Him',  'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4',  93,  0, 30, 9100),
(8, 4, 'Episode 4: DNA Test Surprise',    'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4',   96,  0, 30, 8800),
(8, 5, 'Episode 5: Daddy Never Left',     'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4', 94,  0, 35, 11500);

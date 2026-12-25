-- 初始化默认用户；仅保存 Argon2id 哈希，不保存默认密码明文。

INSERT INTO stack_user (
    id,
    emp_no,
    name,
    password_hash,
    status,
    failed_login_count,
    password_version
) VALUES (
    'bootstrap_user_2036377',
    '2036377',
    '默认用户',
    '$argon2id$v=19$m=65536,t=3,p=1$/U+V52DVgn0YAA4YDkamRA$vkvxiPCqB9ezgv7Cwyf4Afpb/1vP5IyBnXURSdupraU',
    'ACTIVE',
    0,
    1
);

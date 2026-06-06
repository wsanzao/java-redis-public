-- 1.参数列表
local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]

-- 2.数据key
local stockKey = 'seckill:stock:' .. voucherId
-- 【修正点1】：订单Key只拼一个voucherId
local orderKey = 'seckill:order:' .. voucherId

-- 3.脚本业务
-- 3.1判断库存是否充足
local stock = redis.call('get', stockKey)
-- 【修正点2】：增加 stock == nil 的判断，防止报错
if (not stock or tonumber(stock) <= 0) then
    return 1 -- 库存不足
end

-- 3.2判断用户是否下单
if (redis.call('sismember', orderKey, userId) == 1) then
    return 2 -- 用户已下单
end

-- 3.3扣减库存
redis.call('incrby', stockKey, -1)
-- 3.4保存用户下单信息
redis.call('sadd', orderKey, userId)
return 0 -- 下单成功
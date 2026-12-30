-- Locks every requested seat or none of them. Returns the indexes of the seats someone else holds.
-- KEYS: one lock per seat. ARGV[1]: owner, ARGV[2]: time to live in milliseconds.
local taken = {}
for i, key in ipairs(KEYS) do
  local owner = redis.call('GET', key)
  if owner and owner ~= ARGV[1] then
    taken[#taken + 1] = i - 1
  end
end
if #taken == 0 then
  for _, key in ipairs(KEYS) do
    redis.call('SET', key, ARGV[1], 'PX', ARGV[2])
  end
end
return taken

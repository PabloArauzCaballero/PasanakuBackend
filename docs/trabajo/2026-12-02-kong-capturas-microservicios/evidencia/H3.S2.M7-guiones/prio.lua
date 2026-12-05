local ok, t = pcall(require, "kong.router.transform")
print("require", ok, ok and type(t.get_priority) or t)
if not ok then return end
local function p(r) return t.get_priority(r) end
local base = { paths = { "~/api/v1/x" } }
for _, rp in ipairs({0, 100, 300, 400, 410, 1807, 4095, 4096, 8191, 8192, 9999, -1}) do
  print(rp, tostring(p({ paths = { "~/api/v1/x" }, regex_priority = rp })))
end
print("methods300", tostring(p({ paths = { "~/a" }, methods = { "POST" }, regex_priority = 300 })))
print("cmp", p({ paths = { "~/a" }, regex_priority = 4096 }) > p({ paths = { "~/a" }, methods = { "POST" }, regex_priority = 300 }))

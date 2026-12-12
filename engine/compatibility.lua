-- LuaJIT accepts non-finite integer-format arguments in calculation breakdowns;
-- Lua 5.2 throws instead. CalcDefence's 100% Mind Over Matter protected pool is
-- legitimately infinite. Preserve the number in calculations and render its
-- diagnostic text as inf rather than aborting the frame. No math is changed.
do
  local originalFormat=string.format
  local unpackArgs=table.unpack or unpack
  string.format=function(format,...)
    local args,n={...},select('#',...)
    local index=0
    local compatible=format:gsub('%%[-+ #0]*%d*%.?%d*[cdiouxXeEfgGaAqs%%]',function(spec)
      if spec=='%%' then return spec end
      index=index+1
      local value=args[index]
      if type(value)=='number' and (value~=value or value==math.huge or value==-math.huge)
          and spec:sub(-1):match('[diouxX]') then
        args[index]=tostring(value)
        return '%s'
      end
      return spec
    end)
    return originalFormat(compatible,unpackArgs(args,1,n))
  end
end

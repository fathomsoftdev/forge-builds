-- Read-only metadata for the native official-trade query sheet.
-- Category mapping is the original PoB helper. Official stat matching happens
-- against the separately pinned current trade catalogue, without guessing IDs.
local json=require('dkjson')
local helper
local function clean(line) return (line or ''):gsub('%^%d',''):gsub('%^x%x%x%x%x%x%x','') end
function forgeTradeItemMetadata(raw)
  local ok,result=pcall(function()
    local args=json.decode(raw or '{}') or {}
    local tab=build and build.itemsTab
    local slot=tab and tab.slots[args.slotName]
    local item=tab and tab.items[args.itemId]
    assert(item and slot and slot.selItemId==args.itemId,'The equipped item changed. Reopen it to search trade.')
    if not helper then helper=LoadModule('Classes/TradeHelpers') end
    local category=helper.getTradeCategory(args.slotName,item)
    local modifiers=setmetatable({}, {__jsontype='array'})
    local groups={{'implicit',item.implicitModLines},{'enchant',item.enchantModLines},{'rune',item.runeModLines},{'explicit',item.explicitModLines}}
    local environment=build.calcsTab and build.calcsTab.mainEnv
    local bonded=environment and environment.modDB.conditions.CanUseBondedModifiers
    for _,group in ipairs(groups) do
      for index,mod in ipairs(group[2] or {}) do
        if item:CheckModLineVariant(mod) and (not mod.bonded or bonded) then
          local kind=group[1]
          if kind=='explicit' then
            if mod.fractured then kind='fractured'
            elseif mod.desecrated then kind='desecrated'
            elseif mod.crafted then kind='crafted'
            elseif mod.mutated then kind='mutated' end
          end
          local line=clean(itemLib.formatModLine(mod) or mod.line)
          modifiers[#modifiers+1]={key=group[1]..':'..index,index=index,group=group[1],kind=kind,line=line,unsupported=not not mod.extra}
        end
      end
    end
    return {itemId=args.itemId,slotName=args.slotName,name=item.title or item.name or item.baseName,
      baseName=item.baseName,rarity=item.rarity,itemType=item.type,category=category,modifiers=modifiers,
      corrupted=item.corrupted or false,quality=item.quality or 0,itemLevel=item.itemLevel or 0}
  end)
  return json.encode(ok and result or {error=tostring(result):gsub('^.-:%d+:%s*','')})
end

-- Native Gear adapter. Formulae, modifier series, parsing and comparisons stay in PoB.
-- Never call Craft() over an imported item: ordinary unassigned mods would be lost.
local json = require('dkjson')
local function array() return setmetatable({}, {__jsontype='array'}) end
local function clean(s) return (s or ''):gsub('%^%d',''):gsub('%^x%x%x%x%x%x%x','') end
local drafts, order, familyCache, epoch, serial = {}, {}, {}, 0, 0
local function api(fn)
  return function(raw)
    local ok, result = pcall(function() return fn(json.decode(raw or '{}') or {}) end)
    return json.encode(ok and result or {error=tostring(result)})
  end
end
local originalLoad = pobWebLoadBuild
function pobWebLoadBuild(raw)
  epoch=epoch+1;drafts={};order={};familyCache={}
  local result=originalLoad(raw)
  collectgarbage('collect')
  return result
end
local function lines(item, list)
  local result=array()
  for index,mod in ipairs(list or {}) do
    if item:CheckModLineVariant(mod) then
      local row={index=index,line=clean(itemLib.formatModLine(mod) or mod.line)}
      for _,flag in ipairs({'crafted','fractured','desecrated','mutated','bonded','custom'}) do if mod[flag] then row[flag]=true end end
      result[#result+1]=row
    end
  end
  return result
end
local function iconName(item)
  if (item.rarity=='UNIQUE' or item.rarity=='RELIC') and item:GetUniqueDBItem() then return item.title or item.baseName end
  return item.baseName
end
local function detail(item, slotName, id)
  local slot=build.itemsTab.slots[slotName] or {}
  local result={itemId=id or item.id,slot=slotName,name=item.title or item.name or item.baseName,
    baseName=item.baseName,itemType=item.type,rarity=item.rarity,quality=item.quality or 0,
    itemLevel=item.itemLevel,levelReq=(item.requirements and item.requirements.level) or item.levelReq or 0,
    iconName=iconName(item),
    corrupted=item.corrupted or false,doubleCorrupted=item.doubleCorrupted or false,
    mirrored=item.mirrored or false,fractured=item.fractured or false,
    explicitMods=lines(item,item.explicitModLines),implicitMods=lines(item,item.implicitModLines),
    enchantMods=lines(item,item.enchantModLines),runeMods=lines(item,item.runeModLines),
    buffMods=lines(item,item.buffModLines),raw=item:BuildRaw()}
  -- The original getter also filters bonded augments by the actual build condition.
  local env=build.calcsTab and build.calcsTab.mainEnv
  if not (env and env.modDB.conditions.CanUseBondedModifiers) then
    for i=#result.runeMods,1,-1 do if result.runeMods[i].bonded then table.remove(result.runeMods,i) end end
  end
  local wd=item.weaponData and item.weaponData[slot.slotNum or 1]
  if wd then result.weapon={totalDps=wd.TotalDPS,physDps=wd.PhysicalDPS,aps=wd.AttackRate,critChance=wd.CritChance} end
  local ad=item.armourData
  if ad then result.armour={armour=ad.Armour,evasion=ad.Evasion,energyShield=ad.EnergyShield,blockChance=ad.BlockChance} end
  if item.flaskData then local f=item.flaskData;result.flask={lifeTotal=f.lifeTotal,manaTotal=f.manaTotal,duration=f.duration,chargesUsed=f.chargesUsed,chargesMax=f.chargesMax} end
  if item.charmData then local f=item.charmData;result.charm={duration=f.duration,chargesUsed=f.chargesUsed,chargesMax=f.chargesMax} end
  result.sockets=item.itemSocketCount or 0;result.runeNames=array()
  for _,name in ipairs(item.runes or {}) do if name~='None' then result.runeNames[#result.runeNames+1]=name end end
  return result
end
local function visible(slot)
  if slot.inactive then return false end
  local set=build.itemsTab.activeItemSet.useSecondWeaponSet and 2 or 1
  if slot.weaponSet and slot.weaponSet~=set then return false end
  if slot.nodeId and not build.spec.allocNodes[slot.nodeId] then return false end
  if type(slot.shown)=='function' then local ok,shown=pcall(slot.shown);if not ok or not shown then return false end
  elseif slot.shown==false then return false end
  return true
end
forgeGearState=api(function(args)
  local result={weaponSet=build.itemsTab.activeItemSet.useSecondWeaponSet and 2 or 1,items=array(),slots=array()}
  local ordered={};for name,slot in pairs(build.itemsTab.slots) do if visible(slot) then ordered[#ordered+1]={name=name,slot=slot} end end
  table.sort(ordered,function(a,b) local ao=build.itemsTab.slotOrder[a.name] or 10000;local bo=build.itemsTab.slotOrder[b.name] or 10000;if ao~=bo then return ao<bo end return a.name<b.name end)
  for _,row in ipairs(ordered) do
    local name,slot=row.name,row.slot
    local group=name:find('Jewel') and 'jewel' or name:find('Flask') and 'flask' or name:find('Charm') and 'charm' or 'equipment'
    result.slots[#result.slots+1]={slotName=name,displayName=slot.label or name,itemId=slot.selItemId or 0,group=group,weaponSet=slot.weaponSet}
    local item=build.itemsTab.items[slot.selItemId]
    if item then result.items[#result.items+1]=detail(item,name,slot.selItemId) end
  end
  return result
end)
local originalSlotItems=pobWebGetSlotItems
function pobWebGetSlotItems(raw)
  local result=json.decode(originalSlotItems(raw))
  if result and not result.error then for _,row in ipairs(result) do local item=build.itemsTab.items[row.itemId];if item then row.iconName=iconName(item) end end end
  return json.encode(result)
end
local function integer(value,low,high,label)
  assert(type(value)=='number' and value==math.floor(value) and value>=low and value<=high,'Invalid '..label)
  return value
end
local function roll(value)
  if value==nil then return .5 end
  assert(type(value)=='number' and value==value and value>=0 and value<=1,'Roll must be between 0 and 100%.')
  return value
end
local function clone(item)
  local result=new('Item'):Item(item:BuildRaw());assert(result.base,'PoB could not clone this item.')
  result.id=item.id
  return result
end
local function validate(draft)
  assert(draft and draft.epoch==epoch and draft.tab==build.itemsTab,'This item preview expired. Reopen the item.')
  local original=build.itemsTab.items[draft.itemId]
  local slot=build.itemsTab.slots[draft.slotName]
  assert(original and original:BuildRaw()==draft.sourceRaw,'The source item changed. Reopen the item.')
  assert(slot and (slot.selItemId or 0)==draft.occupantId,'The equipped item changed. Reopen the item.')
  local occupant=build.itemsTab.items[draft.occupantId]
  assert((occupant and occupant:BuildRaw() or '')==draft.occupantRaw,'The equipped item changed. Reopen the item.')
  return draft
end
local function resolve(args)
  if args.token then
    local draft=validate(drafts[args.token])
    assert((not args.itemId or args.itemId==draft.itemId) and (not args.slotName or args.slotName==draft.slotName),'This preview belongs to a different item.')
    return draft
  end
  local id=integer(args.itemId,1,1000000,'item ID')
  local tab=build.itemsTab;local source=tab.items[id];local slot=tab.slots[args.slotName]
  assert(source and slot and tab:IsItemValidForSlot(source,args.slotName),'Choose a compatible saved item and slot.')
  local occupant=tab.items[slot.selItemId]
  return {epoch=epoch,tab=tab,itemId=id,slotName=args.slotName,sourceRaw=source:BuildRaw(),
    occupantId=slot.selItemId or 0,occupantRaw=occupant and occupant:BuildRaw() or '',item=clone(source),changes=array()}
end
local function template(line)
  return clean(itemLib.applyRange(line,0,1)):gsub('%-?%d+%.?%d*','#'):gsub('%s+',' ')
end
local function emptyAffixes(item)
  -- ParseRaw only assigns crafting limits to a crafted catalogue item. Let PoB
  -- derive those limits from this base and its own modifier rules on the clone.
  item.prefixes={};item.suffixes={};item.crafted=true;item:BuildAndParseRaw()
  for _,name in ipairs({'prefixes','suffixes'}) do
    local limit=item[name].limit or item.affixLimit/2
    item[name]={limit=limit};for index=1,limit do item[name][index]={modId='None'} end
  end
end
local function families(item)
  if item.rarity~='RARE' and item.rarity~='MAGIC' then return array() end
  local key=item.baseName..':'..item.rarity
  if familyCache[key] then return familyCache[key] end
  -- Use the real desktop series builder on an isolated catalogue clone. The
  -- ordinary imported item's affix assignments and lines remain untouched.
  local catalog=clone(item);emptyAffixes(catalog)
  local result=array()
  for _,kind in ipairs({'Prefix','Suffix'}) do
    local control={slider={}}
    local output=kind=='Prefix' and 'prefixes' or 'suffixes'
    if (catalog[output].limit or catalog.affixLimit/2)>0 then build.itemsTab:UpdateAffixControl(control,catalog,kind,output,1) end
    for _,series in ipairs(control.list or {}) do
      if type(series)=='table' and series.modList and #series.modList>0 then
        result[#result+1]={id=kind..':'..table.concat(series.modList,','),label=kind..' · '..clean(series.label),modList=series.modList}
      end
    end
  end
  familyCache[key]=result
  return result
end
local function span(item,index,mod)
  -- Adjacent flat imported lines do not prove that they came from one hybrid
  -- affix. Editing one line must never silently consume its neighbour.
  if #mod~=1 then return end
  local replaced=array()
  for offset,line in ipairs(mod) do
    local old=item.explicitModLines[index+offset-1]
    if not old or old.extra or not item:CheckModLineVariant(old) or template(old.line)~=template(line) then return end
    for _,flag in ipairs({'custom','crafted','fractured','desecrated','mutated','unscalable','variantList','corruptedRange'}) do
      local a,b=old[flag],item.explicitModLines[index][flag]
      if a~=b and (type(a)~='table' or type(b)~='table' or not tableDeepEquals(a,b)) then return end
    end
    replaced[#replaced+1]=index+offset-1
  end
  return replaced
end
local function modifierChoices(item,index,catalog)
  local choices=array()
  if item.explicitModLines[index].extra or item.explicitModLines[index].desecrated or item.explicitModLines[index].mutated or item.explicitModLines[index].crafted then return choices end
  local assigned
  if item.crafted and not item.explicitModLines[index].custom then
    for _,name in ipairs({'prefixes','suffixes'}) do
      for _,assignment in ipairs(item[name]) do
        local mod=item.affixes[assignment.modId]
        if mod then for _,line in ipairs(mod) do if template(line)==template(item.explicitModLines[index].line) then
          if assigned or #mod~=1 then return choices end
          assigned=assignment.modId
        end end end
      end
    end
  end
  for _,family in ipairs(catalog) do
    local ownsAssignment=not assigned
    for _,id in ipairs(family.modList) do if id==assigned then ownsAssignment=true end end
    local replaced
    if ownsAssignment then for _,id in ipairs(family.modList) do replaced=span(item,index,item.affixes[id]);if replaced then break end end end
    if replaced then
      local choice={id=family.id,label=family.label,replaces=replaced,tiers=array()}
      for i=#family.modList,1,-1 do
        local id=family.modList[i];local mod=item.affixes[id]
        local minimum,maximum={},{}
        for _,line in ipairs(mod) do minimum[#minimum+1]=itemLib.applyRange(line,0,1);maximum[#maximum+1]=itemLib.applyRange(line,1,1) end
        local tier=#family.modList-i+1
        local levelOK=not item.itemLevel or (mod.level or 0)<=item.itemLevel
        local label=(item.type=='Jewel' and item.base.subType~='Abyss') and 'Modifier · ' or 'T'..tier..' · '
        choice.tiers[#choice.tiers+1]={id=id,tier=tier,label=label..(mod.affix or mod.type),requiredLevel=mod.level or 0,
          available=levelOK and #mod==1,unavailableReason=not levelOK and 'Needs a higher item level' or #mod~=1 and 'Contains multiple modifier lines' or nil,minLine=table.concat(minimum,'\n'),maxLine=table.concat(maximum,'\n')}
      end
      choices[#choices+1]=choice
    end
  end
  return choices
end
local function editor(draft)
  local item=draft.item;local result={item=detail(item,draft.slotName,draft.itemId),qualityEditable=item.quality~=nil and not not item.base.quality,
    qualityMax=99,modifiers=array(),ranges=array(),variants=array(),bases=array()}
  local catalog=families(item)
  for index,mod in ipairs(item.explicitModLines or {}) do
    if item:CheckModLineVariant(mod) then result.modifiers[#result.modifiers+1]={index=index,line=clean(itemLib.formatModLine(mod) or mod.line),choices=modifierChoices(item,index,catalog)} end
  end
  for index,mod in ipairs(item.rangeLineList or {}) do result.ranges[#result.ranges+1]={index=index,label=clean(itemLib.formatModLine(mod) or mod.line),range=mod.range} end
  for index,label in ipairs(item.variantList or {}) do result.variants[#result.variants+1]={index=index,label=label} end
  return result
end
forgeGearEditor=api(function(args) return editor(resolve(args)) end)
local function applyOperation(item,op)
  assert(type(op)=='table','Choose an item edit.')
  if op.kind=='quality' then
    assert(item.quality~=nil and item.base.quality,'This item has no quality control in PoB.')
    local value=integer(op.value,0,99,'quality');local before=item.quality;item.quality=value;item:BuildAndParseRaw()
    return 'Quality: '..before..'% → '..value..'%'
  elseif op.kind=='range' then
    local index=integer(op.lineIndex,1,#(item.rangeLineList or {}),'roll index');local line=item.rangeLineList[index]
    local before=clean(itemLib.formatModLine(line) or line.line);line.range=roll(op.roll);item:BuildAndParseRaw()
    return 'Roll: '..before..' → '..clean(itemLib.formatModLine(item.rangeLineList[index]) or line.line)
  elseif op.kind=='variant' then
    local index=integer(op.value,1,#(item.variantList or {}),'variant');item.variant=index;item:BuildAndParseRaw()
    return 'Variant: '..item.variantList[index]
  elseif op.kind=='tier' then
    assert(item.rarity=='RARE' or item.rarity=='MAGIC','Unique modifiers do not have rare modifier tiers.')
    local index=integer(op.lineIndex,1,#item.explicitModLines,'modifier index')
    local choices=modifierChoices(item,index,families(item));local chosen,mod,tier
    for _,choice in ipairs(choices) do if choice.id==op.familyId then chosen=choice;for _,entry in ipairs(choice.tiers) do if entry.id==op.modId then mod=item.affixes[entry.id];tier=entry;break end end end end
    assert(chosen and mod and tier,'This modifier family or tier is not available for the selected line.')
    assert(tier.available,tier.unavailableReason or 'This tier is unavailable.')
    local first=item.explicitModLines[index];local before=clean(itemLib.formatModLine(first) or first.line);local value=roll(op.roll)
    if item.crafted and not first.custom then
      local assigned,ids={},{}
      for _,series in ipairs(families(item)) do if series.id==chosen.id then for _,id in ipairs(series.modList) do ids[id]=true end end end
      for _,name in ipairs({'prefixes','suffixes'}) do for _,assignment in ipairs(item[name]) do if ids[assignment.modId] then assigned[#assigned+1]=assignment end end end
      assert(#assigned<=1,'Several assigned affixes share this line. Keep the imported modifier unchanged.')
      if assigned[1] then assigned[1].modId=op.modId;assigned[1].range=value end
    end
    local replacement={}
    for _,line in ipairs(mod) do
      local row={line=line,range=value,modTags=mod.modTags}
      for _,flag in ipairs({'custom','crafted','fractured','desecrated','mutated','unscalable','variantList','corruptedRange'}) do row[flag]=first[flag] end
      replacement[#replacement+1]=row
    end
    for i=#chosen.replaces,1,-1 do table.remove(item.explicitModLines,chosen.replaces[i]) end
    for i=#replacement,1,-1 do table.insert(item.explicitModLines,index,replacement[i]) end
    -- Keep existing unknown requirements. Use PoB's own Craft() only on a fresh
    -- one-affix probe to raise the requirement when the selected tier needs it.
    local probe=clone(item);emptyAffixes(probe)
    probe[mod.type=='Prefix' and 'prefixes' or 'suffixes'][1]={modId=op.modId,range=value};probe:Craft()
    item.requirements.level=math.max(item.requirements.level or 0,probe.requirements.level or 0)
    item:BuildAndParseRaw()
    return 'Replace '..before..' with '..tier.label..': '..clean(itemLib.formatModLine(item.explicitModLines[index]) or item.explicitModLines[index].line)
  end
  error('This item edit is not supported yet.')
end
forgeGearPreview=api(function(args)
  local source=resolve(args);assert(#source.changes<32,'Equip this planned copy before adding more edits.')
  local candidate=clone(source.item);local description=applyOperation(candidate,args.operation)
  assert(build.itemsTab:IsItemValidForSlot(candidate,source.slotName),'The planned item is not compatible with this slot.')
  local tab=build.itemsTab;local temporary=-1;while tab.items[temporary] do temporary=temporary-1 end
  candidate.id=temporary;candidate:BuildModList();tab.items[temporary]=candidate
  local ok,comparison=pcall(pobWebCalcItemImpact,json.encode({itemId=temporary,slotName=source.slotName}))
  tab.items[temporary]=nil;candidate.id=source.itemId;candidate:BuildModList()
  assert(ok,tostring(comparison));comparison=json.decode(comparison);assert(comparison and not comparison.error,comparison and comparison.error or 'PoB could not compare this edit.')
  local changes=array();for _,change in ipairs(source.changes) do changes[#changes+1]=change end;changes[#changes+1]=description
  serial=serial+1;local token='gear-'..epoch..'-'..serial
  local draft={epoch=source.epoch,tab=source.tab,itemId=source.itemId,slotName=source.slotName,sourceRaw=source.sourceRaw,
    occupantId=source.occupantId,occupantRaw=source.occupantRaw,item=candidate,changes=changes}
  drafts[token]=draft;order[#order+1]=token;if #order>24 then drafts[table.remove(order,1)]=nil end
  return {token=token,item=detail(candidate,source.slotName,source.itemId),deltas=comparison.deltas,changes=changes}
end)
-- Craft from a base: the desktop "Craft item..." flow. A fresh crafted item
-- (never an imported one) gets PoB's own prefix/suffix slots and Craft().
local crafts,craftOrder={},{}
local function craftRarity(base)
  if base.type=='Transcendent Limb' then return 'NORMAL' end
  if base.flask or base.type=='Charm' or (base.type=='Jewel' and base.subType=='Charm') then return 'MAGIC' end
  return 'RARE'
end
local function craftBases(slotName)
  local result=array();local D=build.data
  for _,kind in ipairs(D.itemBaseTypeList) do
    for _,entry in ipairs(D.itemBaseLists[kind]) do
      local probe={type=entry.base.type,base=entry.base,baseName=entry.name,rarity=craftRarity(entry.base)}
      local ok,valid=pcall(build.itemsTab.IsItemValidForSlot,build.itemsTab,probe,slotName)
      if ok and valid then result[#result+1]={name=entry.name,label=clean(entry.label),baseName=entry.name,iconName=entry.name,
        subtitle=kind..(entry.base.req and entry.base.req.level and (' · level '..entry.base.req.level) or '')} end
    end
  end
  return result
end
forgeCraftBases=api(function(args)
  assert(type(args.slotName)=='string' and build.itemsTab.slots[args.slotName],'Choose an equipment slot.')
  return {bases=craftBases(args.slotName)}
end)
local function newCraft(baseName,itemLevel)
  -- 1.0 PREVIEW (PoB2 dev): itemBases is keyed by metadata id; names resolve through data.getItemBase.
  local entry=build.data.itemBases[baseName] or (build.data.getItemBase and build.data.getItemBase(baseName));assert(entry and not entry.hidden,'Choose a base type.')
  baseName=entry.name or baseName
  local item=new('Item'):Item();item.name=baseName;item.base=entry;item.baseName=baseName
  item.charmLimit=entry.charmLimit;item.spiritValue=entry.spiritValue
  for _,list in ipairs({'buffModLines','enchantModLines','runeModLines','classRequirementModLines','implicitModLines','explicitModLines','sockets','runes'}) do item[list]={} end
  item.quality=entry.quality and 0 or nil
  if entry.socketLimit and (entry.weapon or entry.armour or entry.tags.wand or entry.tags.staff or entry.tags.sceptre) then
    for i=1,entry.socketLimit do item.sockets[i]={group=0} end;item.itemSocketCount=#item.sockets
  end
  item.rarity=craftRarity(entry);if item.rarity~='NORMAL' then item.crafted=true end
  if item.rarity=='RARE' then item.title='Forge Craft' end
  if entry.implicit then local n=1
    for line in entry.implicit:gmatch('[^\n]+') do local modList,extra=modLib.parseMod(line)
      item.implicitModLines[#item.implicitModLines+1]={line=line,extra=extra,modList=modList or {},modTags=entry.implicitModTypes and entry.implicitModTypes[n] or {}};n=n+1 end
  end
  if entry.variantList then item.variantList=copyTable(entry.variantList,true);item.variant=1;item.baseLines={} end
  if entry.type=='Jewel' and entry.subType=='Radius' then item.jewelRadiusLabel='Small' end
  item.itemLevel=itemLevel;item:NormaliseQuality();item:BuildAndParseRaw()
  if item.crafted then emptyAffixes(item);item.itemLevel=itemLevel;item:Craft() end
  return item
end
local function seriesFor(item,kind,index)
  local output=kind=='Prefix' and 'prefixes' or 'suffixes';local control={slider={}}
  build.itemsTab:UpdateAffixControl(control,item,kind,output,index)
  local result=array()
  for _,series in ipairs(control.list or {}) do
    if type(series)=='table' and series.modList and #series.modList>0 then
      local family={id=kind..':'..table.concat(series.modList,','),label=clean(series.label),tiers=array()}
      -- poe2db order: lowest tier first, T1 last.
      for i,id in ipairs(series.modList) do
        local mod=item.affixes[id];local low,high={},{}
        for _,line in ipairs(mod) do low[#low+1]=itemLib.applyRange(line,0,1);high[#high+1]=itemLib.applyRange(line,1,1) end
        local ok=not item.itemLevel or (mod.level or 0)<=item.itemLevel
        family.tiers[#family.tiers+1]={id=id,tier=#series.modList-i+1,label='T'..(#series.modList-i+1)..' · '..(mod.affix or kind),
          requiredLevel=mod.level or 0,available=ok,unavailableReason=not ok and 'Needs item level '..(mod.level or 0) or nil,
          minLine=clean(table.concat(low,'\n')),maxLine=clean(table.concat(high,'\n'))}
      end
      local top=family.tiers[#family.tiers]
      family.subtitle=#family.tiers..(#family.tiers==1 and ' tier' or ' tiers')..' · T1 needs item level '..top.requiredLevel
      result[#result+1]=family
    end
  end
  return result
end
local function craftSlots(item,kind)
  local output=kind=='Prefix' and 'prefixes' or 'suffixes';local rows=array()
  if not item.crafted then return rows end
  for index=1,(item[output].limit or item.affixLimit/2) do
    local affix=item[output][index] or {modId='None'};local mod=item.affixes[affix.modId];local row={index=index,modId=affix.modId or 'None'}
    if mod then local text={};for _,line in ipairs(mod) do text[#text+1]=clean(itemLib.applyRange(line,affix.range or .5,1)) end
      row.line=table.concat(text,'\n');row.affix=mod.affix;row.range=affix.range or .5;row.requiredLevel=mod.level or 0 end
    rows[#rows+1]=row
  end
  return rows
end
local function craftState(draft)
  local item=draft.item
  serial=serial+1;local token='craft-'..epoch..'-'..serial
  crafts[token]=draft;craftOrder[#craftOrder+1]=token;if #craftOrder>24 then crafts[table.remove(craftOrder,1)]=nil end
  return {token=token,slotName=draft.slotName,itemLevel=item.itemLevel,item=detail(item,draft.slotName,0),prefixes=craftSlots(item,'Prefix'),suffixes=craftSlots(item,'Suffix')}
end
local function craftDraft(token)
  local draft=crafts[token];assert(draft and draft.epoch==epoch,'This craft expired. Start it again.')
  return draft
end
local function copyCraft(draft)
  local item=new('Item'):Item(draft.item:BuildRaw());assert(item.base,'PoB could not copy this craft.')
  return {epoch=draft.epoch,slotName=draft.slotName,item=item}
end
forgeCraftStart=api(function(args)
  assert(type(args.slotName)=='string' and build.itemsTab.slots[args.slotName],'Choose an equipment slot.')
  local level=integer(args.itemLevel or 82,1,100,'item level')
  local item=newCraft(args.baseName,level)
  assert(build.itemsTab:IsItemValidForSlot(item,args.slotName),'This base does not fit '..args.slotName..'.')
  return craftState({epoch=epoch,slotName=args.slotName,item=item})
end)
forgeCraftChoices=api(function(args)
  local draft=craftDraft(args.token);local kind=args.kind=='Suffix' and 'Suffix' or 'Prefix'
  local output=kind=='Prefix' and 'prefixes' or 'suffixes'
  local index=integer(args.index,1,(draft.item[output].limit or draft.item.affixLimit/2),'affix slot')
  return {kind=kind,index=index,families=seriesFor(draft.item,kind,index)}
end)
forgeCraftSet=api(function(args)
  local draft=copyCraft(craftDraft(args.token));local item=draft.item
  if args.itemLevel~=nil then
    item.itemLevel=integer(args.itemLevel,1,100,'item level');item:Craft()
    return craftState(draft)
  end
  assert(item.crafted,'This base has no prefixes or suffixes.')
  local kind=args.kind=='Suffix' and 'Suffix' or 'Prefix';local output=kind=='Prefix' and 'prefixes' or 'suffixes'
  local index=integer(args.index,1,(item[output].limit or item.affixLimit/2),'affix slot')
  if args.modId=='None' then item[output][index]={modId='None'}
  else
    local found
    for _,family in ipairs(seriesFor(item,kind,index)) do for _,tier in ipairs(family.tiers) do if tier.id==args.modId then found=tier end end end
    assert(found,'This modifier cannot go in this slot. It may clash with another modifier on the item.')
    assert(found.available,found.unavailableReason or 'This tier is unavailable.')
    item[output][index]={modId=args.modId,range=roll(args.roll)}
  end
  item:Craft()
  return craftState(draft)
end)
forgeCraftPreview=api(function(args)
  local draft=craftDraft(args.token);local tab=build.itemsTab
  local candidate=new('Item'):Item(draft.item:BuildRaw())
  assert(tab:IsItemValidForSlot(candidate,draft.slotName),'The crafted item is not compatible with this slot.')
  local temporary=-1;while tab.items[temporary] do temporary=temporary-1 end
  candidate.id=temporary;candidate:BuildModList();tab.items[temporary]=candidate
  local ok,comparison=pcall(pobWebCalcItemImpact,json.encode({itemId=temporary,slotName=draft.slotName}))
  tab.items[temporary]=nil
  assert(ok,tostring(comparison));comparison=json.decode(comparison);assert(comparison and not comparison.error,comparison and comparison.error or 'PoB could not compare this craft.')
  return {deltas=comparison.deltas,item=detail(draft.item,draft.slotName,0)}
end)
forgeCraftApply=api(function(args)
  local draft=craftDraft(args.token);local tab=build.itemsTab
  local item=new('Item'):Item(draft.item:BuildRaw())
  assert(tab:IsItemValidForSlot(item,draft.slotName),'This item no longer fits its target slot.')
  local previous=tab.slots[draft.slotName].selItemId or 0
  tab:AddItem(item,true)
  local result=json.decode(pobWebEquipItem(json.encode({itemId=item.id,slotName=draft.slotName})))
  if not result or result.error then
    tab.items[item.id]=nil;for i=#tab.itemOrderList,1,-1 do if tab.itemOrderList[i]==item.id then table.remove(tab.itemOrderList,i) end end
    tab.slots[draft.slotName]:SetSelItemId(previous);tab:PopulateSlots();build.buildFlag=true;pcall(runCallback,'OnFrame')
    error(result and result.error or 'PoB could not equip the crafted item.')
  end
  crafts={};craftOrder={}
  return {success=true,itemId=item.id}
end)
forgeGearApply=api(function(args)
  local draft=validate(drafts[args.token]);local item=new('Item'):Item(draft.item:BuildRaw());local tab=build.itemsTab
  assert(tab:IsItemValidForSlot(item,draft.slotName),'This item no longer fits its target slot.')
  tab:AddItem(item,true)
  local result=json.decode(pobWebEquipItem(json.encode({itemId=item.id,slotName=draft.slotName})))
  if not result or result.error then
    tab.items[item.id]=nil;for i=#tab.itemOrderList,1,-1 do if tab.itemOrderList[i]==item.id then table.remove(tab.itemOrderList,i) end end
    tab.slots[draft.slotName]:SetSelItemId(draft.occupantId);tab:PopulateSlots();build.buildFlag=true;pcall(runCallback,'OnFrame')
    error(result and result.error or 'PoB could not equip the planned copy.')
  end
  drafts={};order={}
  return {success=true,itemId=item.id}
end)

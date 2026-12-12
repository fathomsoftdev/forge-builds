local json = require('dkjson')
function forgeGemCatalog(arg)
  local result = {}
  for id, gem in pairs(build.data.gems or {}) do
    if gem.name and gem.grantedEffect and gem.gameId then
      result[#result+1] = {id=id,name=gem.name,gameId=gem.gameId,variantId=gem.variantId,support=gem.grantedEffect.support or false,
        color=gem.grantedEffect.color or 0}
    end
  end
  table.sort(result,function(a,b) return a.name<b.name end)
  return json.encode(result)
end

-- Validate headless imports before PoB can open an invisible conversion dialog.
local originalLoadBuild = pobWebLoadBuild
function pobWebLoadBuild(arg)
  local a=json.decode(arg)
  local parsed,err=common.xml.ParseXML(a and a.xml or '')
  if err or not parsed or not parsed[1] or parsed[1].elem~='PathOfBuilding2' then
    return json.encode({error='This is not a valid PoB2 build.'})
  end
  local version
  for _,section in ipairs(parsed[1]) do
    if type(section)=='table' and section.elem=='Build' then version=section.attrib.targetVersion or legacyTargetVersion;break end
  end
  if version~=liveTargetVersion then
    return json.encode({error='This build needs conversion to the current PoB2 format before import.'})
  end
  local result=json.decode(originalLoadBuild(arg))
  if result.error then return json.encode(result) end
  if not build or build.targetVersion~=liveTargetVersion or not build.spec or not build.skillsTab or not build.itemsTab or not build.calcsTab or not build.calcsTab.mainOutput then
    return json.encode({error='PoB2 could not initialize this build.'})
  end
  return json.encode(result)
end

local originalEquipItem = pobWebEquipItem
function pobWebEquipItem(arg)
  local a=json.decode(arg)
  local items=build and build.itemsTab
  local item=items and a and items.items[a.itemId]
  if not item or not a.slotName or not items.slots[a.slotName] or not items:IsItemValidForSlot(item,a.slotName) then
    return json.encode({error='This item cannot be equipped in that slot.'})
  end
  return originalEquipItem(arg)
end

local originalAddItem = pobWebAddCustomItem
function pobWebAddCustomItem(arg)
  local result=json.decode(originalAddItem(arg))
  if result.success then
    local slots={}
    local item=build.itemsTab.items[result.itemId]
    for name in pairs(build.itemsTab.slots) do
      if build.itemsTab:IsItemValidForSlot(item,name) then slots[#slots+1]=name end
    end
    table.sort(slots)
    result.validSlots=slots
  end
  return json.encode(result)
end
function forgeBuildStatus(arg)
  local version = ''
  local f = io.open('/pob/src/manifest.xml','r')
  if f then version=f:read('*a');f:close() end
  return json.encode({manifest=version,level=build.characterLevel,className=build.className,
    allocated=build.spec and build.spec.allocNodes and #build.spec.allocNodes or 0})
end
function forgeSetCharacter(arg)
  local a=json.decode(arg)
  if a.classId and a.classId~=build.spec.curClassId then build.spec:SelectClass(a.classId) end
  if a.ascendancyId then build.spec:SelectAscendClass(a.ascendancyId) end
  if a.level then
    build.characterLevel=a.level
    build.characterLevelAutoMode=false
    if build.controls and build.controls.characterLevel then build.controls.characterLevel:SetText(tostring(a.level)) end
  end
  build.modFlag=true;build.buildFlag=true
  local ok,err=pcall(runCallback,'OnFrame')
  if not ok then return json.encode({error=tostring(err)}) end
  return json.encode({success=true})
end

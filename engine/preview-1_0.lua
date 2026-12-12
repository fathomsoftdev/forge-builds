-- FORGE (our code), 1.0 PREVIEW ONLY.
-- preview1 gave Duelist/Shadow a zero-damage unarmed placeholder. PoB2 dev now
-- ships their real unarmed data (src/Modules/Data.lua), so the placeholder is gone;
-- forgePreviewStatus reports any class that would still lack it (expected: none).
forgePreviewUnknownUnarmed = {}
do
  local tree = data and data.unarmedWeaponData and main and main.LoadTree and main:LoadTree(latestTreeVersion)
  if tree and tree.classes then
    for classId, class in pairs(tree.classes) do
      if type(classId) == 'number' and not data.unarmedWeaponData[classId] then
        forgePreviewUnknownUnarmed[#forgePreviewUnknownUnarmed + 1] = class.name or tostring(classId)
      end
    end
    table.sort(forgePreviewUnknownUnarmed)
  end
end
-- PoB's own "convert tree" action: the active passive tree is copied to another
-- tree version as a new tree set; the original set stays (switch in Build sets).
function forgeConvertTree(arg)
  local json = require('dkjson')
  local a = json.decode(arg or '{}') or {}
  if not build or not build.spec or not build.treeTab then return json.encode({ error = 'No build is loaded.' }) end
  if not a.version or not treeVersions[a.version] then return json.encode({ error = 'Unknown passive tree version.' }) end
  if build.spec.treeVersion == a.version then return json.encode({ error = 'This passive tree already uses that version.' }) end
  local oldTitle = build.spec.title or ''
  local ok, err = pcall(function() build.treeTab:ConvertToVersion(a.version, false, false, true) end)
  if not ok then return json.encode({ error = 'Tree conversion failed: ' .. tostring(err) }) end
  -- PoB copies the old title; two sets with one title make PoB's loadout sync
  -- (Build:SyncLoadouts) jump back to the last of them on load. Name the copy.
  local label = a.version == '1_0' and '1.0 preview tree' or (a.version:gsub('_', '.') .. ' tree')
  build.spec.title = oldTitle ~= '' and (oldTitle .. ' (' .. label .. ')') or label
  if build.treeTab.SetActiveSpec then build.treeTab:SetActiveSpec(build.treeTab.activeSpec) end
  build.buildFlag = true
  local frameOk, frameErr = pcall(runCallback, 'OnFrame')
  if not frameOk then return json.encode({ error = tostring(frameErr) }) end
  return json.encode({ success = true, treeVersion = build.spec.treeVersion })
end
-- Level slider (read only): the build's own tree sets as authored, with PoB2's own
-- counts (PassiveSpec:CountAllocNodes) and PoB2's own act/quest table (Build.lua builds
-- build.acts from Data/QuestRewards.lua). Nothing here allocates, selects or saves.
function forgeLevelPlan(arg)
  local json = require('dkjson')
  if not build or not build.treeTab or not build.treeTab.specList then return json.encode({ error = 'No build is loaded.' }) end
  local acts = {}
  for i, a in ipairs(build.acts or {}) do acts[i] = { level = a.level, questPoints = a.questPoints } end
  local quests = {}
  for _, q in ipairs(data.questRewards or {}) do
    if q.questPoints then quests[#quests + 1] = { act = q.Act, type = q.Type, description = q.Description, area = q.Area, info = q.Info, stat = q.Stat, areaLevel = q.AreaLevel, points = q.questPoints } end
  end
  local out = build.calcsTab and build.calcsTab.mainOutput or {}
  local specs = {}
  for i, spec in ipairs(build.treeTab.specList) do
    local used, asc, secondary, sockets, ws1, ws2 = spec:CountAllocNodes()
    local nodes = {}
    for id in pairs(spec.allocNodes) do nodes[#nodes + 1] = id end
    table.sort(nodes)
    specs[i] = { title = spec.title or '', treeVersion = spec.treeVersion, nodes = nodes, used = used, ascendancy = asc, secondaryAscendancy = secondary,
      weaponSet1 = ws1, weaponSet2 = ws2, active = (i == build.treeTab.activeSpec) }
  end
  return json.encode({ acts = acts, quests = quests, maxWeaponSets = build.maxWeaponSets, extraPoints = out.ExtraPoints or 0,
    extraWeaponSetPoints = out.PassivePointsToWeaponSetPoints or 0, specs = specs })
end
function forgePreviewStatus(arg)
  return require('dkjson').encode({ treeVersion = build and build.spec and build.spec.treeVersion or '', latest = latestTreeVersion, unknownUnarmed = forgePreviewUnknownUnarmed })
end

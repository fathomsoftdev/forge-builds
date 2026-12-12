import { stripTypeScriptTypes } from 'node:module';
import { readFileSync, writeFileSync, mkdirSync, copyFileSync } from 'node:fs';
import { resolve } from 'node:path';
const root = resolve(import.meta.dirname, '..');
const source = resolve(root, 'upstream/packages/web/src/worker');
const assets = resolve(root, 'app/src/main/assets');
mkdirSync(resolve(assets, 'engine'), {recursive:true});
mkdirSync(resolve(assets, 'licenses'), {recursive:true});
for (const name of ['calc-worker', 'lua-shims']) {
  let code = stripTypeScriptTypes(readFileSync(resolve(source, name+'.ts'), 'utf8'), {mode:'transform'});
  code = code.replace('from "./lua-shims"', 'from "./lua-shims.js"')
             .replace('"../../wasm/lua.mjs"', '"../wasm/lua.mjs"');
  if(name==='calc-worker') {
    if(!code.includes('skipAutoSelect: !!msg.skipAutoSelect'))throw new Error('Pinned skill query source changed');
    code=code.replace('skipAutoSelect: !!msg.skipAutoSelect','skipAutoSelect: msg.skipAutoSelect !== false');
    if(!code.includes('local skipAutoSelect = args and args.skipAutoSelect'))throw new Error('Pinned Lua skill query changed');
    code=code.replace('local skipAutoSelect = args and args.skipAutoSelect','local skipAutoSelect = not args or args.skipAutoSelect ~= false');
    // 1.0 PREVIEW: pob-lua.json is now PoB2 dev (scripts/bundle-pob-dev.mjs), which ships the 1_0 tree itself.
    // 1.0 PREVIEW (PoB2 dev): classes are constructed as new("Item"):Item(raw); new() no longer takes constructor arguments.
    const itemNew='local ok, newItem = pcall(new, "Item", args.rawText)';
    if(code.split(itemNew).length!==2)throw new Error('Pinned custom item source changed');
    code=code.replace(itemNew,()=>'local ok, newItem = pcall(function() return new("Item"):Item(args.rawText) end)');
    const lua=['extensions.lua','gear.lua','trade.lua','preview-1_0.lua'].map(name=>readFileSync(resolve(root,'engine',name),'utf8')).join('\n');
    const compatibility=readFileSync(resolve(root,'engine/compatibility.lua'),'utf8');
    code=code.replace('bridge_exec(ALL_SHIMS)',`bridge_exec(ALL_SHIMS + ${JSON.stringify(compatibility)})`);
    // Reject stale stat-set selections before any build/save mutation.
    const oldPartSwitch="  -- Switch stat set (same as Build.lua:460-466)\n  local srcInstance = activeSkill.activeEffect.srcInstance\n  local grantedEffectId = activeSkill.activeEffect.grantedEffect.id\n  srcInstance.statSet = srcInstance.statSet or {}\n";
    const checkedPartSwitch="  -- A stale or malformed part choice must never enter a saved build.\n  local effect = activeSkill.activeEffect\n  local granted = effect.grantedEffect\n  local srcInstance = effect.srcInstance\n  local parts = granted and granted.statSets\n  local index = args.partIndex\n  if not srcInstance or not parts or type(index) ~= \"number\" or\n      index < 1 or index > #parts or index ~= math.floor(index) or not parts[index] then\n    return dkjson.encode({ error = \"That skill part is not available. Reopen the skill and choose one of its current parts.\" })\n  end\n  local grantedEffectId = granted.id\n  srcInstance.statSet = srcInstance.statSet or {}\n";
    if(code.split(oldPartSwitch).length!==2)throw new Error('Pinned skill part handler changed');
    code=code.replace(oldPartSwitch,()=>checkedPartSwitch);
    const start=code.indexOf('function pobWebGetGemsData('),end=code.indexOf('function pobWebGetAvailableSupports(');
    if(start<0||end<start)throw new Error('Pinned gem response source changed');
    const gems=code.slice(start,end)
      .replace('for _, gem in ipairs(group.gemList or {}) do','for gemIndex, gem in ipairs(group.gemList or {}) do')
      .replace('table.insert(gems, {',`local availableLevels = {}
        for level in pairs(grantedEffect and grantedEffect.levels or {}) do
          if type(level) == 'number' and level >= 1 and level % 1 == 0 then
            availableLevels[#availableLevels+1] = level
          end
        end
        table.sort(availableLevels)
        local compatible = true
        if isSupport then
          compatible = false
          for _, activeSkill in ipairs(group.displaySkillList or {}) do
            if calcLib.canGrantedEffectSupportActiveSkill(grantedEffect,activeSkill) then
              compatible = true
              break
            end
          end
        end
        -- 1.0 PREVIEW (PoB2 dev): a granted-skill group can also hold the user's own gems
        -- (CalcSetup folds them together), so only the granted gem itself follows its source.
        local editable = not (gem.fromItem or gem.fromTree) and not (gemIndex == 1 and group.source and group.source ~= '')
        local sourceDescription = ''
        if not editable then
          if group.sourceItem then
            sourceDescription = 'Granted by your equipment. Its level is controlled by the granting item.'
            if group.slot and group.slot ~= '' then
              sourceDescription = 'Granted by equipment in ' .. group.slot .. '. Its level is controlled by that item.'
            end
          elseif group.sourceNode then
            sourceDescription = 'Granted by your passive tree. Its level follows PoB character and passive rules.'
          else
            sourceDescription = 'This skill is granted by another source. Its level is controlled by that source.'
          end
        end
        table.insert(gems, {`)
      .replace('name = name,',`index = gemIndex, name = name,
          baseLevel = gem.level or 1,
          baseQuality = gem.quality or 0,
          availableLevels = availableLevels,
          editable = editable,
          compatible = compatible,
          sourceDescription = sourceDescription,`)
      .replace('slot = group.slot or "",','source = group.source or "", slot = group.slot or "",');
    code=code.slice(0,start)+gems+code.slice(end);
    code=code.replace('initialized = true;',`const nativeError = bridge_exec(${JSON.stringify(lua)});\nif(nativeError) throw new Error(nativeError);\ninitialized = true;`);
    const bundleURL = 'await fetch("/data/pob-lua.json")';
    if (code.split(bundleURL).length !== 2) throw new Error('Pinned calculator bundle loader changed');
    code = code.replace(bundleURL, 'await fetch(ruleset === "legacy" ? "/data/pob-lua-legacy.json" : "/data/pob-lua.json")');
    code = 'let ruleset = "launch";\n' + code;
    code += `
const handleEngineMessage = self.onmessage;
self.onmessage = async event => {
  const msg = event.data;
  if (msg.type !== 'loadBuild' || !msg.ruleset || msg.ruleset === ruleset) return handleEngineMessage(event);
  if (msg.ruleset !== 'legacy' && msg.ruleset !== 'launch') {
    respond(msg._id, {type:'loadBuild', success:false, error:'Unknown calculation ruleset'});
    return;
  }
  // Retain the current build until the replacement runtime has booted and accepted the XML.
  const previous = {ruleset, Module, bridge_exec, bridge_call_json, bridge_init, initialized};
  let result;
  try {
    ruleset = msg.ruleset;
    initialized = false;
    if (!(await initEngine())) throw new Error('The matching calculation rules could not start.');
    result = JSON.parse(bridge_call_json('pobWebLoadBuild', JSON.stringify({xml:msg.xml})));
    if (result.error) throw new Error(result.error);
  } catch (error) {
    ({ruleset, Module, bridge_exec, bridge_call_json, bridge_init, initialized} = previous);
    respond(msg._id, {type:'loadBuild', success:false, error:String(error)});
    return;
  }
  respond(msg._id, {type:'loadBuild', success:true, allocatedNodes:result.allocatedNodes});
};
`;
    const dispatch=/switch\s*\(\s*msg\.type\s*\)\s*\{/;
    if(!dispatch.test(code))throw new Error('Pinned worker dispatch source changed');
    code=code.replace(dispatch,`if(msg.type === 'forge') {\ntry {\nconst value=bridge_call_json(msg.name,JSON.stringify(msg.args||{}));\nrespond(_id,{type:'forge',data:JSON.parse(value)});\n} catch(error) { respond(_id,{type:'forge',error:String(error)}); }\nreturn;\n}\nswitch (msg.type) {`);
  }
  writeFileSync(resolve(assets, 'engine', name+'.js'), code);
}
copyFileSync(resolve(root,'upstream/LICENSE'),resolve(assets,'licenses/PoB-Web-LICENSE.txt'));
copyFileSync(resolve(root,'upstream/packages/web/src/utils/item-icon-map.json'),resolve(assets,'data/item-icon-aliases.json'));
writeFileSync(resolve(assets,'engine/index.html'),`<!doctype html><meta charset="utf-8"><title>Local calculation runtime</title>
<script>
window.addEventListener('error',event=>NativeEngine.onMessage(JSON.stringify({type:'fatal',message:event.message||'The calculation runtime could not start.'})));
window.addEventListener('unhandledrejection',event=>NativeEngine.onMessage(JSON.stringify({type:'fatal',message:String(event.reason)})));
</script>
<script type="module">
const worker = new Worker('./calc-worker.js', {type:'module'});
worker.onmessage = event => NativeEngine.onMessage(JSON.stringify(event.data));
worker.onerror = event => NativeEngine.onMessage(JSON.stringify({type:'fatal',message:event.message}));
window.sendToEngine = message => worker.postMessage(message);
NativeEngine.onMessage(JSON.stringify({type:'hostReady'}));
</script>`);
console.log('Prepared pinned PoB worker and local engine host.');
const processorPath=resolve(root,'upstream/packages/web/src/components/PassiveTree/tree-processor.ts');
const processor=stripTypeScriptTypes(readFileSync(processorPath,'utf8'),{mode:'transform'});
const {processTree}=await import('data:text/javascript;base64,'+Buffer.from(processor).toString('base64'));
const tree=JSON.parse(readFileSync(resolve(assets,'data/tree.json'),'utf8'));
const normalized=processTree(tree);
const native={treeVersion:'0_5',nodes:[...normalized.nodes.values()],connections:normalized.connections,classes:tree.classes,bounds:normalized.bounds};
writeFileSync(resolve(assets,'data/native-tree.json'),JSON.stringify(native));
console.log('Prepared '+native.nodes.length+' native passive nodes using the upstream tree processor.');

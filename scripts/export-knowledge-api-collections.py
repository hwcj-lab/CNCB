"""按知识发现模块和三个测试用例导出离线Postman集合；不连接或启动服务。"""
import json
from pathlib import Path
from urllib.parse import urlencode, quote

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs' / 'api-json'
KNOWLEDGE = OUT / '01-知识发现接口'
TESTS = OUT / '02-测试用例接口'
SCHEMA = 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json'
AUTHOR = '13bb969b122df3e0f498a05a80f851b49a5d5e991ed830c31791954a840dfebe'
INSTITUTION = '4e80a968bb8faf72e888d9211c7b76c99662f2656f3122b5c749a085734cddd3'
VARIABLES = {
    'baseUrl': 'http://127.0.0.1:8080', 'snapshotId': '2',
    'scope': 'TOTAL', 'trendScope': 'BIOSAMPLE', 'keyword': 'GSA',
    'authorQuery': 'Xiangjian Zheng', 'institutionQuery': 'Tianjin Medical University',
    'fundQuery': 'National Natural Science Foundation of China',
    'authorKey': AUTHOR, 'institutionKey': INSTITUTION, 'fundKey': '',
    'recordId': 'P%3A36057605', 'databaseId': '1', 'toolId': '28',
    'dimensionId': '', 'discipline': 'SAMPLE', 'dataType': 'DNA',
    'year': '2022', 'relationDatabaseCode': 'BIOPROJECT',
    'relationIdentifierType': 'PMID', 'relationIdentifier': '36057605',
}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def req(name, endpoint, params=None, description='', capture='', status=200):
    params = params or {}
    raw = '{{baseUrl}}' + endpoint
    if params:
        raw += '?' + urlencode(params, quote_via=quote, safe='{}')
    checks = [
        f'pm.test("HTTP状态为{status}", () => pm.response.to.have.status({status}));',
        'let body; try { body = pm.response.json(); } catch (e) {}',
        'pm.test("响应为统一JSON封装", () => { pm.expect(body).to.be.an("object"); ["code", "message", "data", "timestamp"].forEach(k => pm.expect(body).to.have.property(k)); });',
    ]
    if status == 200:
        checks.append('pm.test("业务状态OK", () => pm.expect(body.code).to.eql("OK"));')
    if capture:
        checks.append('if (pm.response.code === 200 && body && body.code === "OK") { ' + capture + ' }')
    return {'name': name, 'request': {'method': 'GET',
            'header': [{'key': 'Accept', 'value': 'application/json'}],
            'url': {'raw': raw, 'host': ['{{baseUrl}}'],
                    'path': endpoint.strip('/').split('/'),
                    'query': [{'key': k, 'value': str(v)} for k, v in params.items()]},
            'description': description or name},
            'event': [{'listen': 'test', 'script': {'type': 'text/javascript', 'exec': checks}}],
            'response': []}


def folder(name, items, description=''):
    return {'name': name, 'description': description, 'item': items}


def collection(name, items):
    return {'info': {'name': name, 'schema': SCHEMA,
                    'description': '对应当前代码的GET接口集合。只检查HTTP与统一响应格式，不表示业务验收通过。默认快照2；请按本机数据修改集合变量。资源、专利、基金项目及工具执行边界见README。'},
            'variable': [{'key': k, 'value': v, 'type': 'string'} for k, v in VARIABLES.items()],
            'item': items}


def search(name, **kwargs):
    return req(name, '/api/knowledge/search',
               {'snapshotId': '{{snapshotId}}', 'scope': '{{scope}}', 'page': '1', 'size': '20', **kwargs},
               'target=ALL/PAPER/RESOURCE/PATENT；仅返回科研成果，不混入数据库/工具目录。sort=RELEVANCE/NAME/YEAR。学科是快照冻结的数据库主题。',
               'pm.collectionVariables.unset("recordId"); const r=(body.data.items||[]).find(x=>["PAPER","RESOURCE","PATENT"].includes(x.kind)); if(r) pm.collectionVariables.set("recordId",encodeURIComponent(r.id));')


def entities(kind):
    return req(kind+'完整对象搜索', '/api/knowledge/entities/'+kind,
               {'snapshotId': '{{snapshotId}}', 'scope': '{{trendScope}}', 'sort': 'COUNT', 'page': '1', 'size': '20',
                **({'authorName': '{{authorQuery}}', 'institutionName': '{{institutionQuery}}', 'authorMatch': 'EXACT'} if kind == 'AUTHOR' else {})},
               '读取完整整理成员，不受Top50限制。AUTHOR支持authorName＋institutionName，AND匹配同一署名行；authorMatch默认EXACT，CONTAINS为姓名片段。FUND按资助方。先执行本接口，再执行同类型趋势。',
               f'pm.collectionVariables.unset("{kind.lower()}Key"); const r=(body.data.items||[])[0]; if(r) pm.collectionVariables.set("{kind.lower()}Key",r.key);')


def trend(kind, records=False, year=False):
    p = {'snapshotId': '{{snapshotId}}', 'scope': '{{trendScope}}'}
    if records:
        p.update(page='1', size='10')
    if year:
        p.update(fromYear='{{year}}', toYear='{{year}}')
    return req(kind+('单年成果' if year else '成果列表' if records else '年度趋势'),
               '/api/knowledge/entities/'+kind+'/{{'+kind.lower()+'Key}}/'+('records' if records else 'trend'), p,
               'key由前面的同类型对象搜索写入；scope须保持一致。指标为年度去重产出量，不是综合科研能力评分。')


detail = lambda: req('成果元数据详情及来源', '/api/knowledge/records/{{recordId}}',
                    {'snapshotId': '{{snapshotId}}'},
                    'recordId是搜索返回id的URL编码值，不是原始表自增ID。默认样本标题/年份缺失，正式验收应换完整样本。来源业务键用于关联查询。',
                    'const s=(body.data.sources||[])[0]; if(s){const k=s.sourceKey||"",p=k.indexOf(":"),t=k.slice(0,p);pm.collectionVariables.set("relationDatabaseCode",s.sourceCode);pm.collectionVariables.set("relationIdentifierType",t==="PAPER"?"PAPER_ID":["PMID","DOI"].includes(t)?t:"SOURCE_KEY");pm.collectionVariables.set("relationIdentifier",["PAPER","PMID","DOI"].includes(t)?k.slice(p+1):k);}')
relations = lambda: req('按真实来源业务键查询关联文献', '/api/collection/publication-relations/publications',
                       {'databaseCode': '{{relationDatabaseCode}}', 'identifierType': '{{relationIdentifierType}}',
                        'identifier': '{{relationIdentifier}}', 'page': '1', 'size': '100'},
                       '先执行成果详情以提取真实sourceKey。无关联结果不表示已通过关联目标导航测试；关系为当前已采集关系。')
contracts = lambda: req('四类服务接口契约', '/api/knowledge/contracts', description='返回地址、参数、鉴权说明及响应字段；当前工具服务是目录与官方入口。')
options = lambda: req('快照范围、类型、主题、别名词表', '/api/knowledge/options', {'snapshotId': '{{snapshotId}}'})
versions = lambda: req('现有快照列表', '/api/research-snapshots', description='手动选择SUCCESS版本填snapshotId；不自动选择最新版本，便于固定测试范围。')
stats = lambda: req('固定版本五维统计', '/api/research-snapshots/{{snapshotId}}/result', {'limitPerDimension': '50'},
                    '年度/主题/机构/作者/基金；需同一筛选范围的独立预期汇总校验。自动取首个YEAR维度供穿透例子，其他维度可自行替换。',
                    'pm.collectionVariables.unset("dimensionId"); const groups=body.data.dimensions||{};const rows=Array.isArray(groups)?groups:(groups.YEAR||[]);const r=rows[0];if(r&&r.id)pm.collectionVariables.set("dimensionId",String(r.id));')
drill = lambda: req('统计维度穿透论文', '/api/research-snapshots/{{snapshotId}}/dimensions/{{dimensionId}}/publications', {'page': '1', 'size': '10'}, 'dimensionId必须是该快照统计接口返回的维度数字ID，不是作者成员key。若未自动提取，请从响应手动填写。')

knowledge_items = [folder('01 范围与契约', [versions(), options(), contracts()]),
    folder('02 统一发现', [search('统一检索', query='{{keyword}}', target='ALL', sort='RELEVANCE'),
                         search('类型与学科筛选', target='PAPER', discipline='{{discipline}}', sort='YEAR'),
                         search('来源数据库数据类型筛选', target='PAPER', dataType='{{dataType}}', sort='NAME')]),
    folder('03 对象搜索与年度趋势', [folder(k, [entities(k), trend(k), trend(k, True), trend(k, True, True)]) for k in ['AUTHOR','INSTITUTION','FUND']]),
    folder('04 详情及关联', [detail(), relations()])]
write(KNOWLEDGE/'知识发现.postman_collection.json', collection('知识发现接口', knowledge_items))

case004 = [folder('步骤1 主名称与别名扩展', [options(), search('主名称GSA', query='GSA'), search('别名Genome Sequence Archive', query='Genome Sequence Archive')]),
    folder('步骤2 类型和学科分面', [search('筛选前'), search('仅论文', target='PAPER'), search('论文与样本主题', target='PAPER', discipline='{{discipline}}')]),
    folder('步骤3 学科导航与排序', [search('主题内名称排序', discipline='{{discipline}}', sort='NAME'), search('主题内年份倒序', discipline='{{discipline}}', sort='YEAR')]),
    folder('步骤4 核心实体优先展示', [search('作者名称输入', query='{{authorQuery}}'), search('机构名称输入', query='{{institutionQuery}}'), search('基金资助方名称输入', query='{{fundQuery}}')], '检查priorityEntities在页面优先展示；基金项目编号级验收尚有缺口。')]
write(TESTS/'CSZB-004-知识挖掘分析.postman_collection.json', collection('6.2.1.2.1 / CSZB-004 知识挖掘分析', case004))
case005 = [folder('步骤1 三类成果检索', [versions(), search('论文样本', target='PAPER'), search('科研数据成果样本', target='RESOURCE'), search('专利样本（尚无来源）', target='PATENT')], '现有快照2仅论文；资源须换包含资源的新快照；专利无真实来源。200空列表不能判定样本命中通过。'),
    folder('步骤2 详情与关联导航', [search('选取论文并保存recordId', target='PAPER'), detail(), relations()]),
    folder('步骤3 固定版本五维统计', [stats(), req('数据库统计入口', '/api/research-snapshots/{{snapshotId}}/databases'), drill()]),
    folder('步骤4 人员和机构年度趋势', [folder(k, [entities(k), trend(k), trend(k, True), trend(k, True, True)]) for k in ['AUTHOR','INSTITUTION']])]
write(TESTS/'CSZB-005-知识发现服务.postman_collection.json', collection('6.2.1.2.2 / CSZB-005 知识发现服务', case005))
case008 = [folder('步骤1 四类契约', [contracts(), req('OpenAPI定义', '/v3/api-docs')]),
    folder('步骤2 数据库与实体', [req('数据库列表', '/api/databases'), req('数据库详情', '/api/databases/{{databaseId}}'), search('实体样本发现', target='PAPER'), detail()]),
    folder('步骤3 工具与集成检索', [req('数据库关联工具', '/api/databases/{{databaseId}}/tools'), req('工具详情', '/api/tools/{{toolId}}'), search('集成检索', query='{{keyword}}')], '工具元数据服务，不表示提交或执行远端算法。'),
    folder('步骤4 统一规范与错误响应', [contracts(), req('非法target返回400', '/api/knowledge/search', {'target': 'INVALID'}, status=400)])]
# OpenAPI为原生契约对象，不套ApiResponse，使用专门断言。
case008[0]['item'][1]['event'][0]['script']['exec'] = ['pm.test("HTTP 200",()=>pm.response.to.have.status(200));', 'pm.test("OpenAPI定义",()=>pm.expect(pm.response.json()).to.have.property("openapi"));']
write(TESTS/'CSZB-008-服务接口集成.postman_collection.json', collection('6.2.1.4.1 / CSZB-008 服务接口集成', case008))

# 历史实际响应单独保存；从未收到响应的请求不编造响应，也不当成已通过。
source = ROOT/'docs/test-evidence/20261214/requests.json'
if source.exists():
    records=json.loads(source.read_text(encoding='utf-8'))
    write(TESTS/'历史实测响应.json', {'description': '2026-12-14历史实测记录，不代表当前服务状态或验收通过；页面5173为代理，后端8080。', 'requests':records})
    write(KNOWLEDGE/'知识发现历史响应.json', {'description': '仅筛选/api/knowledge下已记录的真实响应，非模拟数据。', 'requests':[x for x in records if '/api/knowledge/' in x.get('url','')]})

common = '''# 接口JSON使用说明

将本目录的 `*.postman_collection.json` 导入 Postman。变量内置于每个集合，无需额外环境文件；修改集合变量 `baseUrl` 即可换电脑或服务器。默认后端 `http://127.0.0.1:8080`，不要同时启动多个占用8080的后端。

所有请求均为GET，不生成快照、不启动采集或整理。脚本仅写入Postman集合变量。

## 调用顺序与参数

1. 启动你自己的后端，确认MySQL连接正常。先调用快照列表，选择SUCCESS版本填 `snapshotId`，默认2。
2. 对象趋势先执行同类型“完整对象搜索”，将首个对象key写入集合变量；无结果会清除旧key。再调用趋势/成果，保持 `trendScope` 一致（默认BIOSAMPLE，曾有真实趋势成功记录）。基金默认key为空，必须找到真实资助方后执行。
3. 成果检索会保存首个论文/资源/专利的URL编码id为 `recordId`；无对应成果会清除旧recordId，必须重新检索再查详情。详情会从真实sourceKey提取关联查询参数。
4. `dimensionId` 是快照维度数字ID，与对象64位key不同。统计返回中找到所需维度再填；`year` 控制单年穿透。筛选年度趋势用发表/发布年份，不用快照创建年份。
5. `scope` 默认TOTAL用于统一发现；`trendScope` 默认BIOSAMPLE用于趋势例子。正式同范围核对时，将两者设置为同一来源，并保持快照、年份、成果类型一致。需要全范围趋势时把trendScope改TOTAL。
6. `query`最长200；page≥1，size=1..100；年份1500..2200且开始≤结束。统一检索排序RELEVANCE/NAME/YEAR；对象搜索另支持COUNT。数据类型/学科代码以options响应为准。

## 验证边界

- 内置断言只检查HTTP、OK状态及响应封装，不核对业务数量，也不代替测试用例验收。OpenAPI接口是原生OpenAPI对象，已单独处理。
- 当前快照2仅论文；资源需生成包含资源的新快照。专利未接来源，空结果不是通过。选择对应类型后仍受快照范围限制。
- FUND是基金资助方，非独立基金项目编号；工具接口是目录和官方入口，不是远端算法执行服务。
- 历史实测JSON保留真实URL、状态和响应；不表示每个设计请求都已执行。上次实测存在间歇性超时，不能据集合存在就认定当前稳定或全部通过。
- 本地应用当前无强制鉴权；部署网关后按实际鉴权配置补请求认证。

页面：`/knowledge-discovery` 对应统一发现/对象趋势/接口说明；`/research-analysis` 对应快照五维统计；`/tool-recommend` 对应数据库与工具推荐。
'''
for directory in [KNOWLEDGE, TESTS]:
    (directory/'README.md').write_text(common,encoding='utf-8')
(OUT/'README.md').write_text('''# 接口JSON目录

- [01-知识发现接口](01-知识发现接口/README.md)：按模块组织的Postman集合、知识发现历史真实响应。
- [02-测试用例接口](02-测试用例接口/README.md)：按CSZB-004、CSZB-005、CSZB-008的12个步骤组织的三个Postman集合，以及历史实测响应。

集合用于调用，历史响应用于查阅，不混作已通过证明。不会自动启动服务或修改业务数据。

可重复生成：`python -S scripts/export-knowledge-api-collections.py`。
''',encoding='utf-8')
print('Exported API JSON to', OUT)

# 实际调用的完整路径与状态

页面请求经5173代理，后端直连地址为http://127.0.0.1:8080；本表只记录收到的响应，未收到响应的页面超时以截图和报告为准。

| HTTP状态 | 完整URL |
| --- | --- |
| 200 | http://127.0.0.1:5173/api/research-snapshots |
| 200 | http://127.0.0.1:5173/api/knowledge/options?snapshotId=2 |
| 200 | http://127.0.0.1:5173/api/knowledge/contracts |
| 200 | http://127.0.0.1:8080/api/databases |
| 200 | http://127.0.0.1:8080/api/databases/1 |
| 200 | http://127.0.0.1:8080/api/knowledge/search?snapshotId=2&target=TOOL&size=1 |
| 200 | http://127.0.0.1:8080/api/tools/28 |
| 400 | http://127.0.0.1:8080/api/knowledge/search?target=INVALID |
| 200 | http://127.0.0.1:8080/api/knowledge/contracts |
| 200 | http://127.0.0.1:5173/api/research-snapshots/status |
| 200 | http://127.0.0.1:5173/api/research-preparation/status |
| 200 | http://127.0.0.1:5173/api/research-snapshots/latest/result?limitPerDimension=50 |
| 200 | http://127.0.0.1:8080/api/research-snapshots/2/result?limitPerDimension=50 |
| 200 | http://127.0.0.1:5173/api/knowledge/search?snapshotId=2&query=&target=ALL&scope=TOTAL&sort=RELEVANCE&page=1 |
| 200 | http://127.0.0.1:5173/api/knowledge/records/P%3A36057605?snapshotId=2&target=ALL&scope=TOTAL&sort=RELEVANCE |
| 200 | http://127.0.0.1:5173/api/collection/publication-relations/publications?databaseCode=BIOPROJECT&identifierType=PMID&identifier=36057605&page=1&size=100 |
| 200 | http://127.0.0.1:5173/api/knowledge/search?snapshotId=2&query=&target=ALL&scope=BIOSAMPLE&sort=RELEVANCE&page=1 |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/AUTHOR?snapshotId=2&query=&target=ALL&scope=BIOSAMPLE&sort=COUNT&page=1&size=20 |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/AUTHOR/13bb969b122df3e0f498a05a80f851b49a5d5e991ed830c31791954a840dfebe/trend?snapshotId=2&target=ALL&scope=BIOSAMPLE&sort=RELEVANCE |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/AUTHOR/13bb969b122df3e0f498a05a80f851b49a5d5e991ed830c31791954a840dfebe/records?snapshotId=2&target=ALL&scope=BIOSAMPLE&sort=RELEVANCE&page=1&size=10 |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/INSTITUTION?snapshotId=2&query=&target=ALL&scope=BIOSAMPLE&sort=COUNT&page=1&size=20 |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/INSTITUTION/4e80a968bb8faf72e888d9211c7b76c99662f2656f3122b5c749a085734cddd3/trend?snapshotId=2&target=ALL&scope=BIOSAMPLE&sort=RELEVANCE |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/INSTITUTION/4e80a968bb8faf72e888d9211c7b76c99662f2656f3122b5c749a085734cddd3/records?snapshotId=2&target=ALL&scope=BIOSAMPLE&sort=RELEVANCE&page=1&size=10 |
| 200 | http://127.0.0.1:5173/api/knowledge/entities/FUND?snapshotId=2&query=&target=ALL&scope=BIOSAMPLE&sort=COUNT&page=1&size=20 |
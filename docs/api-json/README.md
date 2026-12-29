# 接口JSON目录

- [01-知识发现接口](01-知识发现接口/README.md)：按模块组织的Postman集合、知识发现历史真实响应。
- [02-测试用例接口](02-测试用例接口/README.md)：按CSZB-004、CSZB-005、CSZB-008的12个步骤组织的三个Postman集合，以及历史实测响应。

集合用于调用，历史响应用于查阅，不混作已通过证明。不会自动启动服务或修改业务数据。

可重复生成：`python -S scripts/export-knowledge-api-collections.py`。

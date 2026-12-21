# 综合数据中心系统

杭州零诺数据有限公司的采购、销售、库存、生产、质量、报工和往来结算系统。原功能范围以功能清单的 8 个模块为准，业务规则见需求规格，接口见接口说明书，结构见设计概要。后续按《综合数据中心系统开发需求文档》补了登录验证码、数据看板、采购申请、销售报价、收付款计划、库位预警、工艺路线、不合格处理和系统字典。细化说明在 [docs/开发说明.md](docs/开发说明.md)。

## 本地运行

```bash
cd frontend
npm install
npm run build
cd ../backend
mvn -DskipTests package
java -jar target/idc-1.0.0.jar
```

打开 http://127.0.0.1:8080/ 。演示账号 `admin`，口令 `Init@2026`。车间报工页为 http://127.0.0.1:8080/#/m 。

只改页面时：

```bash
cd frontend && npm run dev
```

开发页在 http://127.0.0.1:5173/ ，接口转发到 8080。

主链路测试：

```bash
cd backend && mvn test -Dtest=ChainIT
```

数据使用 H2 文件库（MySQL 兼容模式），文件在 `backend/data`。这是当前环境没有 MySQL 和 Redis 时的可运行替代，业务口径不变。

## 部署到 101.34.89.163

80 端口上的「RK3588 数据看板」保持不动。本系统使用 8080：

```bash
bash scripts/deploy.sh ubuntu@101.34.89.163
```

部署机需要能 SSH 登录该服务器，并在安全组放行 TCP 8080。完成后访问 http://101.34.89.163:8080/ 。

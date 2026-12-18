# MSHD 2.0 · 多源灾情数据管理服务系统

面向地震应急场景的多源异构灾情数据管理演示系统。系统以 **36 位一体化编码** 为核心，支持业务报送、泛在感知、其他数据、承载体基础数据等多源接入，支持文字、图像、音频、视频等载体，提供编码/解码、全生命周期管理、可视化、时效性存储与旧数据淘汰、角色权限和开放数据接口。

> 本项目不依赖“软件工程项目智能化实践平台”，可独立构建和部署；现场验收采用浏览器演示方式。

## 界面预览

![态势总览](docs/screenshots/dashboard.png)

![编码解码](docs/screenshots/codec.png)

## 1. 快速启动

### 环境要求

- Java 17 或更高版本（推荐 Java 17/21）
- 浏览器：Chrome / Edge
- 源码构建需要 Maven 3.8+（本仓库不强制，直接运行已构建 jar 即可）

### 从源码构建

```bash
mvn clean package
java -jar target/mshd2.jar
```

Windows 也可以直接双击 `start.bat`（或执行 `start.ps1`），脚本会自动查找 `mshd2.jar` 或 `target/mshd2.jar`。

> 如果拿到的是 `dist` 发布包（内含已构建的 `mshd2.jar`），不需要执行 Maven 构建，直接运行包内的 `start.bat` / `start.ps1` 即可。

启动后访问：

```text
http://localhost:8080
```

首次启动会自动创建：

```text
./data/mshd2.mv.db      H2 文件数据库
./data/media/           媒体文件目录
```

并自动载入演示数据。将 `data/` 整个目录备份即可迁移数据。

### Docker 部署

```bash
docker compose up --build -d
```

访问 `http://localhost:8080`。数据挂载在 `./data`。源码仓库中的 Dockerfile 采用 Maven 多阶段构建；`dist` 发布包中的 Dockerfile 直接使用已构建的 jar。

### 可选配置

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `SERVER_PORT` | `8080` | 服务端口 |
| `APP_DATA_DIR` | `./data` | 数据目录，含 H2 数据库和媒体文件 |
| `H2_CONSOLE_ENABLED` | `false` | 是否开启 `/h2-console` 调试台 |
| `RETENTION_CRON` | `0 0 3 * * *` | 自动清理执行时间 |

## 2. 演示账号

| 用户名 | 密码 | 角色 | 主要能力 |
|---|---|---|---|
| `admin` | `admin123` | 系统管理员 | 全部功能、用户管理、来源扩展、重置演示数据 |
| `dataadmin` | `data123` | 数据管理员 | 数据接入、来源扩展、生命周期配置 |
| `analyst` | `analyst123` | 可视化分析员 | 查看态势、数据列表、接口说明 |
| `provider` | `provider123` | 数据提供方 | 数据接入、编码解码、接口上报 |
| `requester` | `requester123` | 数据请求方 | 查询数据、使用 API Key 调用接口 |

演示账号的 API Key 固定为：

```text
admin      mshd2_admin_demo_key_2026
dataadmin  mshd2_data_demo_key_2026
analyst    mshd2_analyst_demo_key_2026
provider   mshd2_provider_demo_key_2026
requester  mshd2_requester_demo_key_2026
```

> 这些账号和 Key 仅用于现场演示。正式部署前请在“用户管理”中修改密码并重新生成 API Key。

## 3. 功能清单

- **一体化编码**：按“震情码 26 位（地理 12 + 时间 14）+ 来源码 3 位 + 载体码 1 位 + 灾情码 6 位”生成 36 位编码。
- **解码工具**：输入任意 36 位编码，还原事件时间、行政区划、来源、载体、灾情大类/子类/指标。
- **多源接入**：Excel/CSV 文本接入、媒体文件批量上传、REST JSON 批量接入。
- **多格式支持**：文字、图像、音频、视频、其他文件；图片直接预览，音频/视频可播放，其他文件可下载。
- **全周期管理**：新增、同 ID 更新、历史版本、删除、淘汰、操作审计；详情抽屉可查看历史快照。
- **来源扩展**：可在现有大类下新增子类来源，或新增来源大类，立即参与编码与解码。
- **时效性存储**：支持按入库时间/事件时间保留 N 天，并可设置最大记录数。
- **旧数据淘汰**：每日 03:00 自动清理，也可在页面手动执行；清理结果有记录。
- **可视化**：ECharts 中国省份分布图、灾情大类、来源构成、载体构成、事件时间趋势、最近接入数据。
- **开放接口**：API Key 保护的查询、详情、统计和文字数据上报接口。
- **角色权限**：五类角色、菜单权限、接口权限、账号启停、密码重置、API Key 重生成。

## 4. 编码规则速查

```text
36 位 = 震情码 26 位 + 来源码 3 位 + 载体码 1 位 + 灾情码 6 位
震情码 = 地理信息码 12 位 + 时间码 14 位（yyyyMMddHHmmss）
灾情码 = 灾情大类 1 位 + 灾情子类 2 位 + 灾情指标 3 位
```

示例：

```text
632626200206202105220204001010302001
```

解码结果：青海省果洛藏族自治州玛多县，2021-05-22 02:04:00，来源 101（后方地震应急指挥部），载体 0（文字），灾情 302001（房屋破坏 / 砖木 / 一般损坏面积）。

演示数据在原始 17 条来源码基础上扩展了 **400 承载体基础数据**，用于演示“来源扩展”。

## 5. 数据接入格式

### 文本 / 表格

支持 `.xlsx`、`.xls`、`.csv`，表头需包含：

```csv
id,description
632626200206202105220204001010302001,3200
```

- `id`：36 位一体化编码，建议在 Excel 中设置为“文本”格式。
- `description`：灾情指标数据或文字描述。
- 文本记录载体码必须为 `0`；非文字记录请使用媒体文件接入。
- 同一 ID 再次导入会覆盖旧值、版本号 +1，并保留历史快照。

现场演示可直接使用：

```text
docs/samples/text-import.csv
docs/samples/text-import-update.csv
docs/samples/130126200206202105220204001991302002.png
```

### 媒体文件

文件名必须为 `36 位编码 + 扩展名`，例如：

```text
632626200206202105220204001201302001.png
```

载体码与扩展名对应关系：

| 载体码 | 类型 | 可用扩展名 |
|---|---|---|
| 1 | 图像 | jpg / jpeg / png / gif / webp / bmp |
| 2 | 音频 | mp3 / wav / ogg / m4a / aac |
| 3 | 视频 | mp4 / webm / mov / m4v / ogv |
| 4 | 其他 | txt / pdf / doc / docx / xls / xlsx / zip / json / xml / csv |

## 6. 开放接口

所有接口都需要 `X-API-Key` 请求头。完整示例也可在系统“数据接口”页查看。

### 查询数据

```bash
curl -H "X-API-Key: mshd2_requester_demo_key_2026" \
  "http://localhost:8080/api/v1/records?page=1&size=20&carrier=1&category=302"
```

支持参数：`keyword`、`source`、`carrier`、`category`、`province`、`from`、`to`、`page`、`size`。

### 单条详情

```bash
curl -H "X-API-Key: mshd2_requester_demo_key_2026" \
  "http://localhost:8080/api/v1/records/632626200206202105220204001010302001"
```

### 统计汇总

```bash
curl -H "X-API-Key: mshd2_requester_demo_key_2026" \
  "http://localhost:8080/api/v1/stats"
```

### 文字数据上报

```bash
curl -X POST "http://localhost:8080/api/v1/records" \
  -H "X-API-Key: mshd2_provider_demo_key_2026" \
  -H "Content-Type: application/json" \
  -d '{"id":"632626200206202105220204001010302001","description":"3200"}'
```

请求体可以是单条对象、数组或 `{"records":[...]}`；只接受文字记录（载体码 0）。媒体文件请使用页面批量上传。

## 7. 生命周期与淘汰规则

默认配置：

- 启用自动清理
- 按 **入库时间** 保留 90 天
- 最大记录数 500
- 每日 03:00 自动执行

演示数据中内置了 3 条入库时间超过 100 天的记录，点击“立即执行清理”应淘汰 3 条；重置演示数据后会重新生成。

> 需求材料中的样例事件发生在 2021 年。如果演示时把时间基准切换为“事件时间”并把保留天数调小，演示数据会被立即淘汰；现场建议保留默认“入库时间”策略，或演示后重置演示数据。

## 8. 现场演示建议顺序

1. 使用 `admin / admin123` 登录，查看态势总览、中国省份分布图和统计图表。
2. 进入“数据管理”，按“现场照片”搜索，打开一条图像记录，查看解码字段、媒体预览和历史版本。
3. 进入“编码解码”，点击“填入示例”后解码；切换到“编码生成”生成 36 位编码。
4. 进入“数据接入”，下载 CSV 模板，导入一条新记录；再次导入同一 ID 观察“更新”计数。
5. 在“数据接入”上传一个 `36 位编码.png` 文件，查看媒体接入结果。
6. 进入“来源字典”，新增 `401 房屋建筑`（大类 4 / 承载体基础数据），然后回到编码页选择新来源。
7. 进入“生命周期”，点击“立即执行清理”，观察淘汰 3 条旧记录；最后在“数据接入”点击“重置并载入演示数据”。
8. 进入“数据接口”，复制 `requester` 的 API Key，用查询接口或“测试接口”演示外部请求。
9. 用 `requester / requester123` 登录，展示角色菜单与权限差异；用 `admin` 登录查看“用户管理”。

更细的逐步演示脚本见 [docs/现场演示步骤.md](docs/现场演示步骤.md)。

## 9. 项目结构

```text
mshd2/
├─ src/main/java/com/mshd2/
│  ├─ config/         初始化数据、拦截器、静态资源配置
│  ├─ common/         统一异常与错误响应
│  ├─ model/          接口响应模型
│  ├─ service/        编码解码、记录、导入、生命周期、演示数据、认证
│  └─ web/            控制器（登录、数据、导入、编码、字典、接口等）
├─ src/main/resources/
│  ├─ application.yml
│  ├─ schema.sql
│  ├─ static/          Vue 3 + ECharts 静态前端（本地打包，无外网依赖）
│  ├─ demo/            演示视频
│  └─ ...
├─ src/test/java/      JUnit 测试
├─ Dockerfile
├─ docker-compose.yml
├─ start.bat / start.ps1
└─ README.md
```

## 10. 测试与验证

```bash
mvn test
```

当前包含编码/解码、异常编码、演示数据、登录和密码哈希测试。

接口快速自测：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/smoke.ps1
```

## 11. 已知边界

本项目为现场演示版，以下能力未实现或未做生产级加固：

- 不包含真实 GIS 底图、图层、点位和实时推送。
- 不包含 Kafka/MQTT、Elasticsearch、Redis、MinIO 等分布式组件。
- 使用 H2 单机文件库，未做读写分离、集群、高可用、备份恢复演练。
- 使用本地文件存储媒体，未做对象存储、病毒扫描和内容审核。
- 使用会话登录和 API Key，未接入 OAuth2/SSO、HTTPS、等保和审计留存策略。
- 行政区划字典仅内置省级和演示涉及的市/县，其余层级按代码显示；未内置全国乡镇/村完整码表。
- 演示账号密码和 API Key 为固定值，仅供验收使用。

这些边界不影响“36 位编码/解码、多源多格式接入、全周期管理与淘汰、可视化、数据请求接口、角色权限”的核心演示闭环。

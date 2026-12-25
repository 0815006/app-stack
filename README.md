# 斯塔克工具

斯塔克工具（Stack）是面向内部工具场景的 Java 21 + Vue 3 全栈项目。本仓库当前提供基础脚手架和首页健康检查，不包含具体业务功能。

## 技术栈

- 后端：Java 21、Spring Boot 3.4、MyBatis Plus 3.5、Flyway
- 前端：Vue 3.5、TypeScript、Vite 6、Element Plus、Pinia、Vue Router
- 数据库：MySQL 8.4，数据库名 `stack_db`

## 默认端口

| 服务 | 端口 |
| --- | ---: |
| 前端开发与内网 Nginx | 8089 |
| Java 后端 | 8099 |
| MySQL | 3306 |

## 目录

```text
java-stack-server/  Java 后端服务
web-stack-vue/      Vue 前端应用
deploy/             部署、打包、代理与服务配置
docs/               后续架构与交付文档
```

## 本地开发

请确保 `JAVA_HOME` 与直接执行 JAR 时使用的 `java` 命令均指向 JDK 21。若机器上同时安装了多个 JDK，请使用 Java 21 的绝对路径启动，或先调整当前终端的环境变量。

后端默认启用 Flyway，连接数据库后会自动执行迁移并创建缺失的数据表。启动前配置数据库环境变量：

```powershell
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_NAME = 'stack_db'
$env:DB_USER = 'stack'
$env:DB_PASSWORD = '本地密码'
Set-Location java-stack-server
mvn spring-boot:run
```

仅在明确需要跳过数据库迁移、先单独启动健康检查时，才临时设置 `FLYWAY_ENABLED=false`。

前端开发：

```powershell
Set-Location web-stack-vue
npm install
npm run dev
```

访问 `http://127.0.0.1:8089`。健康检查接口为 `http://127.0.0.1:8099/api/health`。

## Docker Compose

Compose 从当前进程环境读取密码，仓库内不保存任何真实凭据。启动前至少设置：

```powershell
$env:MYSQL_ROOT_PASSWORD = '本地 root 密码'
$env:MYSQL_PASSWORD = 'stack_db 应用密码'
$env:MYSQL_USER = 'stack'
docker compose -f deploy/docker-compose.yml up --build -d
```

访问 `http://127.0.0.1:8089`。MySQL 映射到宿主机 `3306`，仅用于本地开发。

## 构建与交付

- `deploy/build-server-lan.bat`：构建后端并输出到 `bin/backend-server/`
- `deploy/build-web-lan.bat`：构建前端并输出到 `bin/web-dist/`
- `deploy/winsw/stack-server.xml`：Windows 服务定义模板，数据库密码由系统环境变量提供
- `deploy/nginx-stack-lan.conf`：内网 Nginx 配置模板
- `deploy/deploy-server-tencent.bat`、`deploy/deploy-web-tencent.bat`：云部署脚本，服务器地址与路径均通过环境变量提供

所有部署参数均应通过环境变量或目标服务器上的外部配置文件注入，禁止写入仓库。

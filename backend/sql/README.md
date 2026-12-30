# `yu_fridgechef_db` 数据库初始化与回滚说明

> 以下所有命令均使用 **Windows PowerShell 5.1** 语法（不使用 `&&` 或 `||`），假设已安装 PostgreSQL 15+ 且 `psql` 已加入 `PATH`。若使用非默认主机/端口/用户名，请将示例中的 `-h 127.0.0.1 -p 5432 -U postgres` 替换为实际连接参数。

## 1. 创建数据库 `yu_fridgechef_db`

PostgreSQL 不允许在事务块内执行 `CREATE DATABASE`，请先连接到默认 `postgres` 库创建目标数据库（若已创建可跳过）：

```powershell
psql -h 127.0.0.1 -p 5432 -U postgres -d postgres -c "CREATE DATABASE yu_fridgechef_db WITH ENCODING = 'UTF8' TEMPLATE = template0;"
```

## 2. 执行全量初始化脚本 `init.sql`

切换到项目 `backend/sql` 目录并执行 `init.sql`（脚本支持幂等重复执行）：

```powershell
cd "c:\Users\Asus\Desktop\Graduation Project\yu-fridgechef\backend\sql"
psql -h 127.0.0.1 -p 5432 -U postgres -d yu_fridgechef_db -v ON_ERROR_STOP=1 -f .\init.sql
```

## 3. 核验建表数量与种子数据

执行以下只读校验语句，确认 `public` 模式下存在 **15** 张业务表，且初始管理员与 **44** 条标准食材种子数据写入成功：

```powershell
psql -h 127.0.0.1 -p 5432 -U postgres -d yu_fridgechef_db -c "SELECT COUNT(*) AS table_count FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE';"
psql -h 127.0.0.1 -p 5432 -U postgres -d yu_fridgechef_db -c "SELECT COUNT(*) AS admin_count FROM sys_user WHERE role = 'ADMIN'; SELECT COUNT(*) AS dict_count FROM ingredient_dict WHERE space_id IS NULL;"
```

预期结果：
- `table_count` = `15`
- `admin_count` >= `1`（默认管理员：`username = 'admin'`，本地初始密码见 `init.sql` 注释，登录后请及时修改）
- `dict_count` >= `44`

## 4. 开发环境回滚重置（生产环境严禁执行）

若需在本地开发环境清空全部表结构并重新初始化：

```powershell
cd "c:\Users\Asus\Desktop\Graduation Project\yu-fridgechef\backend\sql"
psql -h 127.0.0.1 -p 5432 -U postgres -d yu_fridgechef_db -v ON_ERROR_STOP=1 -f .\rollback.sql
if ($LASTEXITCODE -eq 0) { psql -h 127.0.0.1 -p 5432 -U postgres -d yu_fridgechef_db -v ON_ERROR_STOP=1 -f .\init.sql }
```

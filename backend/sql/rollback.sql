-- ============================================================================
-- 警告：仅限本地开发环境重置使用，生产环境禁止执行！
-- 用途：按逆序安全清理 yu_fridgechef_db 的全部 15 张业务表，用于重跑 init.sql 前重置环境。
-- ============================================================================

SET client_encoding = 'UTF8';
SET TIME ZONE 'Asia/Shanghai';

DROP TABLE IF EXISTS family_member_profile;
DROP TABLE IF EXISTS shopping_list_item;
DROP TABLE IF EXISTS favorite_recipe;
DROP TABLE IF EXISTS cooking_record;
DROP TABLE IF EXISTS meal_plan_dish;
DROP TABLE IF EXISTS meal_plan;
DROP TABLE IF EXISTS expiry_alert;
DROP TABLE IF EXISTS ai_intake_record;
DROP TABLE IF EXISTS inventory_log;
DROP TABLE IF EXISTS inventory_item;
DROP TABLE IF EXISTS ingredient_dict;
DROP TABLE IF EXISTS space_member;
DROP TABLE IF EXISTS fridge_space;
DROP TABLE IF EXISTS user_dietary_profile;
DROP TABLE IF EXISTS sys_user;

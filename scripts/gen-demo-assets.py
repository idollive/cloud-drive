#!/usr/bin/env python
"""生成演示素材到 .tmp/seed-assets（供 scripts/seed-demo.mjs 上传）。

依赖：Pillow、python-docx、openpyxl（DSH 捆绑 Python 已自带）。
用法：python scripts/gen-demo-assets.py
"""
import os, zipfile, csv, io
from PIL import Image, ImageDraw, ImageFont
from docx import Document
from openpyxl import Workbook

OUT = os.environ.get("ASSETS_OUT", os.path.join(".tmp", "seed-assets"))
os.makedirs(OUT, exist_ok=True)
FONT = r"C:\Windows\Fonts\msyh.ttc"

# 1) docx 项目周报
doc = Document()
doc.add_heading("项目周报（第 12 周）", level=1)
doc.add_paragraph("周期：2026-11-16 ~ 2026-11-22")
doc.add_paragraph("本周完成：")
for t in ["阶段 D 功能测试（89 用例）与性能、安全测试收口",
          "修复文件移动字段不一致、复制功能缺失两处 P1 缺陷",
          "docker compose 一键部署演练通过，修复 3 项部署缺陷"]:
    doc.add_paragraph(t, style="List Bullet")
doc.add_paragraph("下周计划：论文初稿第 1–3 章，Redis 故障策略加固。")
doc.save(os.path.join(OUT, "项目周报-第12周.docx"))

# 2) xlsx 容量规划
wb = Workbook(); ws = wb.active; ws.title = "容量规划"
ws.append(["模块", "当前用量(GB)", "上限(GB)", "使用率"])
for row in [["文件存储", 12.4, 50, "24.8%"], ["版本快照", 3.1, 20, "15.5%"], ["回收站", 0.6, 10, "6.0%"]]:
    ws.append(row)
wb.save(os.path.join(OUT, "容量规划.xlsx"))

# 3) zip 答辩材料
with zipfile.ZipFile(os.path.join(OUT, "答辩材料.zip"), "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("README.txt", "答辩材料：演示脚本、测试报告、部署说明\n")
    z.writestr("演示步骤.md", "1. 登录 demo 账号\n2. 上传文件\n3. 创建分享并下载\n")

# 4) csv 测试数据
with io.open(os.path.join(OUT, "接口测试结果.csv"), "w", encoding="utf-8-sig", newline="") as f:
    w = csv.writer(f); w.writerow(["用例", "模块", "结果"])
    for i, (c, m) in enumerate([("登录成功", "认证"), ("移动文件", "文件"), ("复制文件", "文件"), ("创建分享", "分享"), ("回收站恢复", "回收站")], 1):
        w.writerow([f"TC-{i:03d}", m, "PASS"])

# 5) md 会议纪要
with io.open(os.path.join(OUT, "评审会议纪要.md"), "w", encoding="utf-8") as f:
    f.write("# 阶段 D 评审会议纪要\n\n- 时间：2026-11-19 20:00\n- 结论：D1–D4 通过，进入论文阶段\n- 待办：Redis fail-closed、游客投递流式化、前端设计升级\n")

# 6) png 系统架构图
W, H = 1280, 720
img = Image.new("RGB", (W, H), "#f5f7fb")
d = ImageDraw.Draw(img)
f = lambda sz: ImageFont.truetype(FONT, sz)
d.text((60, 40), "CloudDrive 系统架构", font=f(40), fill="#1f2d3d")
d.text((60, 100), "浏览器 → Nginx → Spring Boot → MySQL / Redis / SeaweedFS", font=f(20), fill="#5b6b7c")
boxes = [("浏览器 (Vue 3)", 60, 200), ("Nginx 反向代理", 360, 200), ("Spring Boot 3 后端", 660, 200),
         ("MySQL 8", 960, 150), ("Redis 7", 960, 280), ("SeaweedFS (S3)", 960, 410)]
for text, x, y in boxes:
    w_, h_ = 240, 90
    d.rounded_rectangle([x, y, x + w_, y + h_], radius=14, fill="white", outline="#3b82f6", width=2)
    tw = d.textlength(text, font=f(20))
    d.text((x + (w_ - tw) / 2, y + h_ / 2 - 12), text, font=f(20), fill="#1f2d3d")
for x1, y1, x2, y2 in [(300, 245, 360, 245), (600, 245, 660, 245), (900, 245, 960, 195), (900, 245, 960, 325), (900, 245, 960, 455)]:
    d.line([x1, y1, x2, y2], fill="#3b82f6", width=3)
d.text((60, 600), "阶段 D 部署形态：docker compose 一键起，Nginx 同源反代 /api", font=f(18), fill="#7b8a9a")
img.save(os.path.join(OUT, "系统架构图.png"))
print("OK", sorted(os.listdir(OUT)))

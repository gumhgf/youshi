# 临沂大学正方教务 · 功能清单（2026-12-03 实测抓取）

抓取环境：一加 PKR110 / 有事 v0.6.6 debug（教务实验室），入口
`https://sdp.lyu.edu.cn/http/webvpn3146b55e2aeee09087ebc4ebe6dbd770/jwglxt/xtgl/index_initMenu.html`。

## 一、登录链路（实测通过）

1. 「我的 → 教务服务 → 成绩查询/考试信息」打开网页外壳；
2. 页面弹「SSO 登录」（勾选服务协议）→ 点「CAS 登录」；
3. 进 CAS「账号登录」（学号/工号 + 密码，**此处无图形验证码**）→ 登录；
4. 落到正方「用户登录」页 → 点「统一身份认证登录」；
5. 进「教学管理信息服务平台 / 我的应用」→ 个人课表查询 / 体测成绩查询 / 准考证打印 / 学生成绩查询。

> 注：直接打开 `https://sdp.lyu.edu.cn/` 根地址在移动 UA 下会 500（「应用没有权限」/「身份验证不受信任」），
> 从教务内页按上面路径走是正常的；网页外壳已默认桌面版 UA。

## 二、菜单（`clickMenu(gnmkdm, path, name)`，去重后 25 项）

| 模块 | gnmkdm | 路径 | 探测结果（200，字节） |
|---|---|---|---|
| 辅修(微专业)报名 | N1053 | /fxgl/fxbm_cxXsfxbmIndex.html | 6953 |
| 重修报名 | N1056 | /cxbm/cxbm_cxXscxbmIndex.html | 7299（当前不可报名） |
| 学生证补办申请 | N106005 | /xszbbgl/xszbbgl_cxXszbbsqIndex.html?doType=details | 5997 |
| 学生转专业申请 | N106204 | /xszzy/xszzysqgl_cxXszzysqIndex.html?doType=details | 7884 |
| 保健课办理 | N250731 | /jxrwbmgl/bjkgl_cxBjkblIndex.html | 6436 |
| 考级项目报名 | N2510 | /kjgl/kjbm_cxXskjbm.html?xmlbfl=1001 | 5895 |
| 教学项目报名 | N2511 | /jxrwbmgl/jxrwxmbm_cxJxrwxmbmIndex.html | 6541 |
| 成绩复查申请 | N303010 | /cjfcgl/cjfcsq_cxCjfcsqIndex.html | 11053 |
| 体测免测申请 | N309540 | /tcgl/tchkgl_cxTchksqIndex.html | 7069 |
| 个人课表查询 | N253508 | /kbcx/xskbcx_cxXskbcxIndex.html | 8920 |
| 自主选课 | N253512 | /xsxk/zzxkyzb_cxZzxkYzbIndex.html | 5030（当前非选课阶段） |
| 毕业审核结果核查 | N105508 | /bygl/bysh_cxByshjgHcIndex.html | 3159 |
| 学生个人课表查询 | N2151 | /kbcx/xskbcx_cxXskbcxIndex.html | — |
| **查询空闲教室** | N2155 | /cdjy/cdjy_cxKxcdlb.html | 34725 |
| 学生选课情况确认 | N2158 | /kbcx/xskbqr_cxXskbqrIndex.html?doType=details | 6804 |
| 选课名单查询 | N255010 | /xkcx/xkmdcx_cxXkmdcxIndex.html | 17840 |
| **学生成绩查询** | N305005 | /cjcx/cjcx_cxDgXscj.html | 9583 |
| **学生考试信息查询** | N358105 | /kwgl/kscx_cxXsksxxIndex.html | 11406 |
| 重修指导查询 | N255730 | /cxzdcx/cxzdcx_cxCxzdcxIndex.html | 371510 |
| 学业预警处理查询 | N305516 | /xyyjjk/xyyjclcx_cxXyyjclcxxsIndex.html | 3072（暂无预警） |
| **体测成绩查询** | N3080099 | /design/viewFunc_cxDesignFuncPageIndex.html | 17248 |
| **学生学业情况查询** | N105515 | /xsxy/xsxyqk_cxXsxyqkIndex.html | 1034974 |
| 准考证打印 | N3581269 | /design/viewFunc_cxDesignFuncPageIndex.html | 25982 |
| 学生周课表查询 | N2154 | /kbcx/xskbcxZccx_cxXskbcxIndex.html | 11400 |
| **学生评价** | N401605 | /xspjgl/xspj_cxXspjIndex.html?doType=details | 5985（有未评项） |

所有条目在当前会话下 HTTP 200 可达；上表「字节」是 GET 首页 HTML 大小，**数据仍由页面内 XHR 取**，
需要点击「查询」后录制接口（教务实验室后续加网络录制即可）。

## 三、已验证的数据接口

### 考试信息（N358105）

```
POST {base}kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105
Content-Type: application/x-www-form-urlencoded; charset=UTF-8
X-Requested-With: XMLHttpRequest

xnm=&xqm=&queryModel.showCount=100&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&_search=false&nd=<ts>&time=1
```

返回 `{"currentPage":1,"totalResult":12,"items":[…]} `，单条字段（实测）：

`kcmc` 课程名、`ksmc` 考试名称（如「2025-2026第二学期集中期末考试」）、`kssj`「2026-07-17(08:00-10:00)」、
`cdmc` 考场「弘毅楼②309d西」、`cdbh` 场地编号「HY2-309-2」、`cdxqmc` 校区「校本部」、`kch` 课程号、
`xf` 学分、`jsxx`「119051/武一微」、`sksj` 上课时间、`ksfs` 考核方式「笔试」、`xnm/xqm/xnmc/xqmmc`。

> 无「座位号」字段（正方此部署不提供）。

### 学业情况（N105515）

服务端渲染页，首屏文本：

```
耿炜杰 同学，您的课程修读情况（供参考）：(统计时间 2026-12-03 19:38:27 之前有效)
当前所有课程平均学分绩点（GPA）： 2.59
计划总课程 148 门；通过 26 门，未通过 1 门；未修 106 门；在读 15 门！
计划外：通过 2 门，未通过 0 门
```

页面本体约 1MB，课程树由内联脚本绘制（`enlink_eval(...)`），DOM 里只有图例
（已修/在修/未修/未过、学分已满/超出/未满、课程替代、节点未过）。
**学校口径 GPA = 2.59，与本 App 按学分加权算出的 2.59 完全一致**，可确认我们的算法与学校一致。
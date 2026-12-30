# MythRpgGw 神話 RPG 核心插件

Goomyth 伺服器的 RPG 分支插件：原創抽獎箱系統 + RPG 玩家檔案地基，
設計上與 GuildWars（公會戰爭）互補，權限節點可直接由 LuckPerms 管理。

> 本插件為原創實作，功能概念參考市面抽獎箱插件（如 Phoenix Crates）的
> 使用體驗，但不包含任何第三方程式碼、素材或設定檔。

目前版本：`0.11.0`。目標：Paper 26.3；Java 25 以上；Folia 相容寫法。

## 已實作

- 抽獎箱：`crates.yml` 定義箱子、鑰匙、加權獎勵（物品／指令／RPG 經驗／全服廣播）
- 虛擬鑰匙（`keys.yml` 持久化）與實體鑰匙（PDC 標記，右鍵寶箱方塊開啟）
- 開箱 GUI 輪盤動畫（原創實作，提前關閉也會發獎，不會吞鑰匙）
- 寶箱方塊：管理員看著方塊 `/myth crate setblock <寶箱>` 設定
- RPG 檔案：等級、經驗曲線、職業欄位（`profiles.yml` 持久化）
- 獎勵可給 RPG 經驗並自動升級通知，之後 GuildWars／任務／Boss 都接這裡
- 職業系統（`classes.yml`）：新手／戰士／遊俠／法師／祭司，基礎屬性＋每級成長
- 四維屬性（力量／敏捷／智力／體力）：升級給屬性點自由分配，實際影響攻擊、速度、生命上限與魔力
- 技能系統：每職業 2 個技能（等級 1／10 解鎖），魔力消耗、冷卻、技能道具右鍵施放
  - 戰士：重擊、戰吼；遊俠：疾風步、散射；法師：火球術、冰霜新星；祭司：治癒之光、神聖護盾
- 轉職冷卻（預設 24 小時，第一次選職業不受限），轉職自動退還屬性點
- 自動建築：內建新手小屋／瞭望塔／公會大廳三種中世紀木石模板
  - 站在建築原點預覽佔地與材料，確認後逐格施工（速度可設定）
  - 材料從背包扣除，取消施工回復原狀並退還材料
  - 每個方塊都發送 BlockPlaceEvent，Residence 等保護插件可拒絕跨界施工
  - 管理員可用選區把任何建築存成自訂模板（`templates/*.yml`）
- 任務系統（`quests.yml`）：打怪／採集／開箱／建築／打 Boss 五種目標，
  等級門檻、同時接取上限、每日重複冷卻，獎勵 RPG 經驗＋寶箱鑰匙
- Boss 系統（`bosses.yml`）：公會守衛者／影騎士／戰爭巨獸，
  血條、傷害統計，死亡時傷害前三名獲得鑰匙＋經驗，現場掉落實體公會戰鑰匙
- 自訂裝備與稀有度（`items.yml`，註解全中文）：普通／稀有／史詩／傳說／神話五階，
  彩色名稱與 Lore、四維屬性加成、需求等級、套裝效果、附魔
  - 屬性可在設定檔修改後 `/myth reload`，也可在遊戲內用 `/myth item setattr` 改手上裝備
  - 來源：新手寶箱出稀有、Boss 掉史詩、公會戰寶箱出傳說與神話
- 公會戰（固定 4 個公會，不分顏色隊伍）：公會報名與成員加入、4 個營地、
  佔領點搶奪（站點 10 秒佔領、敵對公會同時在點上會中斷）、佔領每秒計分、
  擊殺敵對成員計分、同公會免傷、死亡在營地重生；冠軍公會成員得公會戰寶箱鑰匙＋經驗；進行中顯示右側計分板（各公會分數、佔領點歸屬）與上方血條（剩餘時間、領先公會），結束自動還原

## 指令

| 指令 | 用途 | 權限 |
|---|---|---|
| `/myth crate list` | 列出寶箱 | 所有人 |
| `/myth crate preview <寶箱>` | 預覽獎勵與機率 | `mythrpggw.crate.preview` |
| `/myth crate open <寶箱>` | 開箱（先扣實體鑰匙，再扣虛擬） | `mythrpggw.crate.open` 或 `.open.<寶箱>` |
| `/myth crate keys` | 查看虛擬鑰匙 | 所有人 |
| `/myth rpg` | 查看自己的 RPG 檔案 | `mythrpggw.rpg.use` |
| `/myth class list` | 列出職業與技能 | 所有人 |
| `/myth class choose <職業>` | 選擇／轉職 | `mythrpggw.class.choose` |
| `/myth skill list` | 查看技能、魔力與冷卻 | `mythrpggw.skill.use` |
| `/myth skill <技能id>` | 施放技能 | `mythrpggw.skill.use` |
| `/myth skill item <技能id>` | 取得技能道具（右鍵施放） | `mythrpggw.skill.use` |
| `/myth rpg allocate <str\|agi\|int\|vit> [點數]` | 分配屬性點 | `mythrpggw.rpg.use` |
| `/myth rpg resetstats` | 重置屬性點 | `mythrpggw.rpg.use` |
| `/myth build list` | 列出建築模板 | 所有人 |
| `/myth build preview <模板> [0\|90\|180\|270]` | 預覽佔地與材料 | `mythrpggw.build.use` |
| `/myth build place <模板> [角度]` | 在站立位置開始施工（方向預設跟隨面向） | `mythrpggw.build.use` |
| `/myth build cancel` | 取消施工並回復 | `mythrpggw.build.use` |
| `/myth build pos1`／`pos2`、`save <名稱>` | 選區存自訂模板 | `mythrpggw.admin` |
| `/myth quest list` | 任務列表與進行中進度 | 所有人 |
| `/myth quest accept <任務>`／`abandon <任務>` | 接取／放棄任務 | `mythrpggw.quest.use` |
| `/myth boss list` | Boss 列表 | 所有人 |
| `/myth boss spawn <Boss>` | 在自己位置召喚 Boss | `mythrpggw.admin` |
| `/myth item list` | 自訂裝備列表 | 所有人 |
| `/myth item info` | 查看手上裝備屬性 | 所有人 |
| `/myth item give <玩家> <裝備>` | 發放自訂裝備 | `mythrpggw.admin` |
| `/myth item setattr <str\|agi\|int\|vit> <數值>` | 修改手上裝備的屬性 | `mythrpggw.admin` |
| `/myth war register <公會名>` | 以會長身分報名公會戰（固定 4 個名額） | 所有人 |
| `/myth war join <公會名>` / `leave` | 加入（邀請制關閉時）／離開參戰公會 | 所有人 |
| `/myth war invite <玩家>` | 邀請玩家加入公會（5 分鐘有效） | 會長／幹部 |
| `/myth war accept [公會名]` / `decline` / `invites` | 接受／拒絕／查看邀請 | 所有人 |
| `/myth war kick <玩家>` | 踢除成員 | 會長／幹部 |
| `/myth war promote <玩家>` / `demote` | 任命／解除幹部 | 會長 |
| `/myth war members` | 查看公會成員與身分 | 所有人 |
| `/myth war status` | 查看公會、佔領點與分數 | 所有人 |
| `/myth war setpoint <名稱>` / `delpoint <名稱>` | 設定／刪除佔領點 | `mythrpggw.admin` |
| `/myth war setcamp <1~4>` | 設定公會營地（開戰傳送與重生點） | `mythrpggw.admin` |
| `/myth war start` / `stop` / `cancel` | 開戰／結算／取消 | `mythrpggw.admin` |
| `/myth crate givekey <玩家> <寶箱> [數量] [physical]` | 發鑰匙 | `mythrpggw.admin` |
| `/myth crate setblock <寶箱>` | 設定寶箱方塊 | `mythrpggw.admin` |
| `/myth rpg givexp <玩家> <經驗>` | 給 RPG 經驗 | `mythrpggw.admin` |
| `/myth reload` | 重載設定與寶箱定義 | `mythrpggw.admin` |

## 後續規劃

- 自訂裝備詞條與稀有度（抽獎箱獎勵直接產出 RPG 裝備）
- 任務系統與 Boss 掉鑰匙
- 與 GuildWars 連動：公會戰勝利發 `guildwar` 寶箱鑰匙
- PlaceholderAPI 變數（等級、職業、鑰匙數量）

## 建置

安裝 JDK 25 以上及 Maven，使用 PowerShell 7：

```powershell
./build.ps1
# Maven 不在 PATH 時：
./build.ps1 -MavenExecutable '完整路徑/mvn.cmd'
```

## 網站整合 API

唯讀 JSON 狀態 API（`config.yml` 的 `website` 段，註解全中文），預設只綁本機
`http://127.0.0.1:18770`，網站同主機時用反向代理轉發（例如 Nginx Proxy Manager
把 `goomyth.tw/api/myth/` 轉到 `host.docker.internal:18770/api/`），
公開前請設定 `website.token`。

- `GET /api/status`：版本、線上人數、寶箱／職業／任務／Boss／裝備數量、公會戰狀態
- `GET /api/war`：公會戰是否進行、剩餘秒數、4 個公會分數與成員、佔領點歸屬
- `GET /api/health`：`{"ok":true}`

網站端範例（JavaScript）：

```js
const res = await fetch('https://goomyth.tw/api/myth/status');
const data = await res.json();
// data.onlinePlayers、data.war.guilds（各公會分數）、data.war.points
```

輸出為 `target/mythrpggw-0.9.0.jar`，放入 Paper 伺服器 `plugins/` 即可。

## 網站會員綁定（0.10.0）

玩家在遊戲內輸入 `/myth link` 取得 6 位綁定碼（10 分鐘、一次性），
到 goomyth.tw 會員中心（/member/）登入後輸入，即把網站帳號與 Minecraft UUID 綁定。
`/myth link status` 查詢綁定狀態。需要在 `config.yml` 設定 `website.link-secret`
（與網站端相同，不要公開），網站端需安裝對應的會員綁定模組。

## 商店同步（0.11.0）

網站商店（/shop）購買 VIP／禮包後，插件每 60 秒（`website.shop-poll-seconds`）
向網站領取已付款訂單，發放鑰匙、經驗、裝備；VIP 以 `website.vip-command`
同步 LuckPerms 暫時群組。玩家上線時也會立即同步，離線購買不漏發。

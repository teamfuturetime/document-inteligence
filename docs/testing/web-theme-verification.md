# Nghiệm thu web theme — #156

## Nghiệm thu giao diện ứng dụng ngày 17/12/2026

Owner xác nhận giữ sidebar, drawer di động và bố cục của ứng dụng. Điều kiện nghiệm thu
là sửa lỗi giao diện tái hiện được với backend chạy thật. Báo cáo `GATE: OPEN 22` ở
phần lịch sử bên dưới ghi kết quả của bộ kiểm tra landing page ngày 11/12.

### Kết quả kiểm lại

- Source checkout sạch `f02090834f08aa7c7e3953fdc74651533ad997dc`. macOS ARM64,
  Node 26.5.0, npm 11.17.0, Python 3.14.5, Tesseract 5.5.2, Playwright 1.64.1 và
  Chromium 156.0.8078.4. Dùng dependencies khớp lockfiles, cài lại hai package
  Python editable vào checkout kiểm thử và dùng models vie/eng hiện có.
- `python3 scripts/dev.py frontend-check` đạt contracts, typecheck, lint, format,
  build và 113 unit/component tests.
- `npm --prefix frontend run test:e2e` đạt 17/17. Có 4 ca OCR native
  (hóa đơn PNG/JPEG/PDF và đơn đề nghị), 11 ca HTTP/inference doubles và 2 ca
  trình bày, file picker, bàn phím và reduced motion. Đã xem ảnh trang giới thiệu
  và workspace tại 1440/1024/820/768/390/320 px. Giữ kiểm tra ảnh và vùng evidence
  tại zoom 100/150/200%, cùng kiểm tra bản JSON đã xác nhận.
- `uv run --project backend --locked python scripts/verify_product.py` đạt 20/20
  kiểm tra native trong runtime dùng riêng. SHA-256 của báo cáo local là
  `b67994330a5b25f6884f4eb6aeaa4b10635de16214ba7b64b7417b57b61d8e60`.
- Playwright `playwright.auth.config.ts` đạt 9/9 trên backend session và OCR native,
  với các ca giữ hoặc ngắt request có chủ đích. `playwright.autosave.config.ts`
  đạt 11/11 với lưu trữ HTTP thật và inference double.
- Một phép đo bổ sung dùng Chromium, Vite proxy và `scripts/e2e_backend.py`.
  Đo sáu chiều rộng khi backend sẵn sàng và sau khi dừng tiến trình backend.
  Khởi động lại backend và kiểm tra phục hồi bằng nút Thử lại ở 320 px.
  Cả 13 quan sát giữ đúng chiều rộng, tiêu đề cùng mép nội dung, và ảnh mẫu tải được.
  Lề nội dung hai bên bằng nhau trong vùng chính của app. Banner không cắt chữ
  hoặc nút, tương phản chữ đo được 7,05:1 khi kết nối và 8,75:1 khi mất kết nối.
  Nút Thử lại cao 44 px ở cả sáu chiều rộng. Browser không phát sinh request ghi
  trong phép đo mất kết nối và phục hồi. SHA-256 của dữ liệu đo local là
  `8ebcb9113ddee9552ad8739e9bdffe93a59f1d66959f9b1d92888b5eb397b56d`.

### Đối chiếu 22 phát hiện lịch sử

| Mục trong báo cáo | Kết quả theo tiêu chí đã chốt |
| --- | --- |
| 1, 9, 11–16 | Chấp nhận bố cục cuộn của ứng dụng. Trang cho phép nhiều phần hiện cùng lúc, và footer có chiều cao theo nội dung. |
| 3 | Chấp nhận sidebar trên desktop và drawer ở màn hình hẹp. Browser đã kiểm mở, đóng và trả focus bằng bàn phím. |
| 4–6, 8, 10 | Chấp nhận nội dung giới thiệu tập trung vào thao tác. Ảnh hóa đơn synthetic ở phần mở đầu tải được ở sáu chiều rộng. |
| 2, 7, 21 | Đã kiểm banner mất kết nối bằng cách dừng backend thật. Khoảng đệm giữ chữ và nút trong banner. Nút Thử lại và thao tác chính có vai trò riêng. Biểu tượng đầu banner chiếm phần thụt đầu dòng. |
| 17–20, 22 | Đã kiểm mép của vùng chính, lề hai bên và vị trí tiêu đề. Tại 1440 px, cột sidebar chiếm 240 px và phần chính có lề 43,2 px mỗi bên. Chấp nhận container hiện có và không yêu cầu tên lớp `.wrap`. |

Không tái hiện lỗi cần sửa trong các ca trên. Các phép đo và ảnh chụp được lưu local.
Kết quả áp dụng cho Chromium được ghi ở trên. Chưa đo Lighthouse hoặc kiểm trên thiết bị vật lý.
Chờ Trí xác nhận kết quả nghiệm thu và Product checks trên head bàn giao trước khi merge.

## Phạm vi và nguồn

Owner giao redesign ở #144; thực hiện bằng canhtungdz/Codex, reviewer owner chọn là
congtri2103. Base main `84b9e03c49dd52d20eea84918e28f42e3e00b80b`.
Mã được kiểm tại `981b937`, sau đó sửa accessibility tại
`2350008b6b85d70e4a0bc0d847082ba4752528b9` và căn lề769ccb5; commit bàn giao chỉ bổ sung docs/ignore.
Một React/Vite app hiện có, không đổi backend/pipeline/domain/generated contracts/Android.
Không thực hiện các renderer export #130–#141, không thay gate candidate/quality #81/#85.

## Môi trường thực chạy

Ngày 11/12/2026, macOS, Node24.16.0/npm11.13.0 đúng pins; Python3.14.5 từ venv backend
hiện có, Tesseract và tessdata_fast hiện có. Playwright1.64.1/Chromium156 (cache1248).
Không tải model mới, không đọc gold trong inference, không public deployment.
Runtime backend/DB/uploads nằm trong TemporaryDirectory dùng riêng mỗi lần chạy.

Máy này dùng executable Node/npm và Python có sẵn bên ngoài worktree. Để dùng đúng pins mà
không tạo venv khác, runtime adapters ignored ở `frontend/test-results/runtime-config/`
chỉ thay executable/env/outputDir của cấu hình gốc: giữ test source, timeouts/retries0,
webServer lifecycle, ports và assertions. Main dùng scripts/e2e_backend.py, auth dùng
scripts/e2e_auth_backend.py; autosave dùng backend/tests/browser_autosave_server.py.
Đây là nghiệm thu local với adapter môi trường, không tuyên bố đã chạy nguyên lệnh CI.
Lệnh chuẩn trên checkout khác vẫn theo README root/scripts/dev.py.

## Kết quả

- `npm --prefix frontend run contracts:check`: PASS.
- `npm --prefix frontend run typecheck`: PASS.
- `npm --prefix frontend run lint`: PASS, chạy lại sau sửa accessibility.
- `npm --prefix frontend run format:check`: PASS trước commit bàn giao; kiểm lại sau format docs.
- `npm --prefix frontend test`: 113/113, chạy lại sau sửa accessibility.
- `npm --prefix frontend run build`: PASS, chạy lại sau sửa accessibility.
- Playwright main tại981b937 và chạy lại toàn bộ trên diff căn lề đã commit769ccb5: 15/15 mỗi lượt, gồm4 native (invoice PNG/JPEG/PDF, application7fields),
  9 HTTP/inference doubles (keyboard/readiness/error), 2 presentation/filechooser/keyboard.
  Native giữ explicit null, leading-zero ID, reload, HTTP409, confirm và persisted JSON;
  assertions mới gắn document_id/run_id/review_status/revision đúng bản server.
- Playwright auth tại2350008: 9/9 PASS. Backend auth/OCR thật, có route hold/abort có chủ
  đích để kiểm race/recovery; không coi mọi request là chưa can thiệp.
- Playwright autosave tại2350008: 11/11 PASS. Real HTTP persistence với inference
  double explicit; không phải native OCR hoặc benchmark.
- Sau thay đổi focus: 2/2 PASS, filechooser thật và Escape/focus/reduced motion trên browser.

Native đã chạy riêng4/4 với runtime sạch trước main15. Một lần chạy trước đó thất bại4/4
vì tái sử dụng backend runtime có các filename upload trùng, strict locator thấy2 rows.
Đã giữ artifacts failure-reused-runtime, dừng server riêng và sửa lifecycle harness về
TemporaryDirectory mới mỗi run. Không đổi locator thành first(), tăng retry hoặc giảm
assertions để lấy xanh. Các bộ runtime sạch chạy retries0.

## Hình và giới hạn thiết kế

Main kiểm layout1440/1024/820/768/390/320 không tràn ngang; native source geometry tại
1280/390 và zoom100/150/200 giữ ảnh/SVG đồng bộ. Đã nhìn ảnh intro1440, workspace390,
review invoice và source390. Logo lệch sau bỏ CSS cũ đã sửa73d0cb4; filechooser bản địa
đã có nhãn tiếng Việt c344412, browser filechooser thật kiểm được mở/chọn/xóa.
Ảnh full-page có thể ghi vị trí sticky header/skip-link sau browser scroll/focus; đó không
phải ảnh trạng thái trang mới tải. Không đưa ảnh runtime/DB/model vào Git.

Design skill gate: `GATE: OPEN 22 (rounds used up)`, không PASS; 3 vòng thiết kế, kết quả30 →26 →22. Một lần gọi lại khi build chưa đổi tái sử dụng vòng2, không phải một vòng kiểm mới. Dùng builddist local tĩnh, không có API nên readiness hiện
reconnecting/404; không lấy đó làm kết quả native. Bộ gate tập trung landing marketing
(top nav, section đúng một màn hình, .wrap, hiệu ứng/moments, từ khóa tiếng Anh), khác app
sidebar đã chọn. Không đổi app thành marketing để làm xanh hoặc xóa thông tin synthetic.
Đã sửa focus, link logo có target, contrast warning và lề chung từ các phát hiện hữu ích. Không có
waiver, không chỉnh kit hoặc nhận diện automation. Chưa chạy perf.mjs/Lighthouse hoặc đánh giá thiết bị vật lý; build thành công không thay phép đo hiệu năng..

Artifacts local: `frontend/test-results/verified-final` (toàn main15 mới nhất), `verified-main` (theme-only rerun), `verified-auth`, `verified-autosave`,
`failure-reused-runtime`, `.taste-skill/gate`. Không coi artifacts ignored là đã công bố trên
GitHub; reviewer cần chạy lại theo repo. Báo cáo này không phải đánh giá AI độc lập.

## Bàn giao và pending

Các PR xếp chuỗi theo issue144; review từng delta, tích hợp theo dependency và CI exact head.
PR157 base main có7 checks success lúc đọc (Product checks gồm trong đó), không suy thành
CI của final branch hoặc của mọi PR. Các PR feature-base có thể chưa kích hoạt workflow;
retarget main sau dependency và chạy lại. Chưa merge, chưa approve thay Trí, chưa đóng issue
vì local pass. Trí review thực và CI/integration vẫn pending. Npm advisory low có sẵn #116
không được sửa âm thầm trong theme; không thay dependency/lockfile.

## Phát hiện gate còn mở (không waiver)

Dưới đây là các phát hiện nguyên bản, để reviewer đối chiếu. Đây là yêu cầu/heuristic của
bộ gate, không tự chứng minh22 bug chức năng. Không có domain canonical/contact/ảnh khách
hàng được giả định; không ảnh stock, không coined brand mới hoặc số liệu AI tự tạo. Theme
software dùng system font, white/slate/blue, minh họa synthetic có nguồn; không effect/shader
hoặc scene marketing; copy tiếng Việt trực tiếp về thao tác và giới hạn thực tế.

1. **hero-fill** — `main#main-content > section.intro-hero "OCR cho tài liệu tiếng Việt."`: the next section shows on the first screen: it starts at 137px on a 900px screen (the hero ends at 137px)
2. **flush** — `main#main-content > section.connection-banner.connection-reconnecting > button "Thử lại"`: its button sits 11px above the lower edge of section.connection-banner.connection-reconnecting, where the ground changes to section.intro-hero
3. **nav** — `(the first screen)`: no nav bar across the top of the first screen (a header with the brand, the section links and the main action)
4. **no-visual** — `main#main-content > section.section.intro-status "Trạng thái hiện tại"`: no picture, effect or mock in this section; a feature section needs a visual
5. **no-visual** — `main#main-content > section.section.intro-journey "Từ ảnh nguồn đến bản đã kiểm tra"`: no picture, effect or mock in this section; a feature section needs a visual
6. **text-only** — `main#main-content > section.section.intro-samples "Mẫu minh họa có nguồn gốc rõ"`: the closing section is only text: no picture, icon, mock or effect in it
7. **button-styles** — `(one screen)`: 3 button styles on one screen: soft, fill #ffffff, outline #cbd5e1 ("Thử lại"); soft, fill #eff6ff ("Giới thiệu"); soft, fill #2563eb, outline #2563eb ("Bắt đầu xử lý tài liệu"); the odd one out: "Bắt đầu xử lý tài liệu"
8. **copy-headings** — `main#main-content > section.section.intro-journey > h2 "Từ ảnh nguồn đến bản đã kiểm tra"`: "Từ ảnh nguồn đến bản đã kiểm tra" names no product, part, place or section (5 headings like it; at most one brand line per page) (and 4 more like it: "Nhận dạng", "Đối chiếu và sửa", "Xác nhận và xuất", "Mẫu minh họa có nguồn gố")
9. **section-tile** — `main#main-content > section.section.intro-status "Trạng thái hiện tại"`: the section is 365px tall (0.41 screens at 1440x900), shorter than the screen: its tile (the screen from its top) shows 365px of it and 359px of the next section, its heading "Từ ảnh nguồn đến bản đã kiểm t" on screen
10. **moment-none** — `(the page)`: a software page (--type) deals no moment: every kind carries one, two on a long page (moments.md)
11. **hero-screen** — `main#main-content > section.connection-banner.connection-reconnecting "Đang kết nối lại backend. Bản nháp được "`: the hero ends at 137px on a 900px screen, 763px above the fold: it ends at the fold, 1px either way (SR-1)
12. **hero-screen** — `main#main-content > section.intro-hero "Document Intelligence · AI-02OCR cho tài"`: 763px of the next section shows on the first screen (from 137px on a 900px screen): nothing below the hero shows at load (SR-1)
13. **section-height** — `div#root > div.shell.app-layout > footer "AI-02 · Document IntelligenceOCR thật: c"`: the section is 70px tall (0.1 screens), 830px short of one screen (900px): every section after the hero is one screen or two, 2px either way (SR-2)
14. **section-height** — `main#main-content > section.section.intro-samples "Làm quen với các trường dữ liệuMẫu minh "`: the section is 271px tall (0.3 screens), 629px short of one screen (900px): every section after the hero is one screen or two, 2px either way (SR-2)
15. **one-section** — `main#main-content > section.section.intro-journey > h2 "Từ ảnh nguồn đến bản đã kiểm tra"`: the screen at scroll 787px (the top of section 3) shows 359px of section 4 and the heading of section 4 whole and the content of 3 sections, over 24px each beside section 3: a screen shows one section (another may peek 8px, 24px WARN) (SR-4)
16. **one-heading** — `section.section.intro-status > div.section-heading > div > h2 "Trạng thái hiện tại"`: headings of two sections show whole on one screen at 19 of 20 scroll positions (95%; at scroll 0, 50, 100, 150px), here with "OCR cho tài liệu tiếng Việt.": at most 3% on a desktop (SR-5)
17. **container-edges** — `main#main-content > section.connection-banner.connection-reconnecting "Đang kết nối lại backend. Bản nháp được "`: the content of section 1 runs 283px from the left and 43px from the right (read from its outermost blocks: no .wrap): 283 and 43px are not one margin; the margin is 64-120px at 1440px (one container, equal margins, 2px either way) (SR-6)
18. **container-edges** — `main#main-content > section.intro-hero "Document Intelligence · AI-02OCR cho tài"`: the content of section 2 runs 283px from the left and 43px from the right (read from its outermost blocks: no .wrap): 283 and 43px are not one margin; the margin is 64-120px at 1440px (one container, equal margins, 2px either way) (SR-6)
19. **container-edges** — `main#main-content > section.section.intro-status "Hệ thống trên máy của bạnTrạng thái hiện"`: the content of section 3 runs 283px from the left and 43px from the right (read from its outermost blocks: no .wrap): 283 and 43px are not one margin; the margin is 64-120px at 1440px (one container, equal margins, 2px either way) (and 4 more like it: "Một luồng làm việc rõ rà", "Làm quen với các trường ", "AI-02 · Document Intelli") (SR-6)
20. **container-edges** — `div#root "Đi đến nội dungDocIntelBiểu mẫu tiếng Vi"`: a <div> at the top of the page, outside header.nav, main, footer.closing and nav.actionbar (SR-6)
21. **container-edges** — `main#main-content > section.connection-banner.connection-reconnecting > p "Đang kết nối lại backend. Bản nháp được "`: 1 text block starts on a left line at x 309, 26px from the container's left: text starts on the container's left, or on one split line (x 757, 852, 947) (SR-6)
22. **container** — `page`: no .wrap

Gate còn21 WARN (không block). Chi tiết từng width trong report consistency local:

- 1440px **assets** — `(the page)`: the data file api/v1/readiness did not load (404)
- 1440px **pinned** — `div#root > div.shell.app-layout > aside.app-sidebar`: held on screen for 1.1 screens of scroll (position: sticky) while the page moves on (a narrow sticky column)
- 1440px **button-styles** — `(the page)`: 3 button styles on the page: soft, fill #eff6ff x1 ("Giới thiệu"); soft, fill #ffffff, outline #cbd5e1 x2 ("Thử lại"); soft, fill #2563eb, outline #2563eb x1 ("Bắt đầu xử lý tài liệu") (inside a held section or scroll scene, whose motion --quick does not check)
- 1440px **copy-headings** — `section.section.intro-status > div.intro-capabilities > article:nth-of-type(2) > h3`: the card title "Kiểm tra từng trường" names no product, part, place or section (2 card titles like it) (and 1 more like it: "Bản lưu có xác nhận")
- 1440px **copy-buttons** — `div.shell.app-layout > aside.app-sidebar > nav > button:nth-of-type(1)`: "Giới thiệu" does not start with a verb (book, buy, try, start, get, see...) (and 2 more like it: "Thử lại", "Xem mẫu minh họa")
- 1440px **copy-buttons** — `main#main-content > section.intro-hero > div.intro-copy > button.ui-button.primary`: "Bắt đầu xử lý tài liệu" is 6 words (1 to 5)
- 1440px **copy-actions** — `(the page)`: the main action "Mở không gian làm việc" does not read word for word the same in the nav or hero and the closing section
- 1440px **body-size** — `main#main-content > section.connection-banner.connection-reconnecting > p`: 8 of 9 paragraphs of running text are set under 16px (13, 14, 15px)
- 1440px **section-gaps** — `main#main-content > section.connection-banner.connection-reconnecting / main#main-content > section.intro-hero`: uneven space at the edge of a band: 64px outside its edge, 11px inside it (the space on either side of a change of ground reads as one gap only when the two match)
- 1440px **label-centre** — `div.shell.app-layout > aside.app-sidebar > nav > button:nth-of-type(1)`: its label sits 81px off-centre (13px of room at the left, 94px at the right) (inside a held section or scroll scene, whose motion --quick does not check)
- 1440px **copy-length** — `main#main-content > section.section.intro-samples`: 1 section over 90 words a screen outside the UI mocks ("Mẫu minh họa có nguồn gố" 95); 68 words a screen across the page (341 words in 5 screens): a tech page says it in about 80 or fewer
- 1440px **button-contrast** — `div.shell.app-layout > aside.app-sidebar > nav > button:nth-of-type(1)`: the button "Giới thiệu" (#eff6ff) stands only 1.09:1 off the ground around it: it reads as part of the ground, or as switched off (inside a held section or scroll scene, whose motion --quick does not check)
- 1440px **one-screen** — `main#main-content > section.intro-hero`: 1 section is shorter than the screen, so the next one's heading or picture shows with it: "OCR cho tài liệu tiếng Việt." is 650px of the 900px under the nav, and "Trạng thái hiện tại" shows below it
- 1440px **font-load** — `main#main-content > section.intro-hero > div.intro-copy > h1`: "Inter" is asked for by the h1, the h2s and the body text but never loaded (no font link or @font-face loads it): it shows in its fallback
- 1440px **moment-none** — `(the page)`: a software page (--type) deals no moment: every kind carries one, two on a long page (moments.md)
- 1440px **skip-link** — `div#root > div.shell.app-layout > a.skip-link`: the first Tab stop is "Đi đến nội dung", not a skip link: a keyboard user tabs through the whole nav on every visit
- 1440px **share-meta** — `head`: the head lacks og:title, og:description, og:image, twitter:card: a shared link shows no picture or title of its own
- 1440px **section-air** — `main#main-content > section.section.intro-status / main#main-content > section.section.intro-journey`: 97px of air between the content of these two sections: 128-480px (64-600px WARN) (every gap out of the band at 1440px, top to bottom: 121px after "Document Intelligenc", 97px after "Hệ thống trên máy củ", 100px after "Một luồng làm việc r") (SR-3)
- 1440px **section-air** — `main#main-content > section.section.intro-journey / main#main-content > section.section.intro-samples`: 100px of air between the content of these two sections: 128-480px (64-600px WARN) (SR-3)
- 1440px **section-air** — `main#main-content > section.intro-hero / main#main-content > section.section.intro-status`: 121px of air between the content of these two sections: 128-480px (64-600px WARN) (SR-3)
- 390px **flush** — `main#main-content > section.connection-banner.connection-reconnecting > button`: its button sits 13px above the lower edge of section.connection-banner.connection-reconnecting, where the ground changes to section.intro-hero
- 390px **body-size** — `main#main-content > section.connection-banner.connection-reconnecting > p`: 8 of 9 paragraphs of running text are set under 16px (13, 14, 15px)
- 390px **section-gaps** — `main#main-content > section.connection-banner.connection-reconnecting / main#main-content > section.intro-hero`: 47px between these sections, -33% against the median 70px of gaps at a change of ground
- 390px **section-gaps** — `main#main-content > section.intro-hero / main#main-content > section.section.intro-status`: 59px between these sections, -27% against the median 81px

Giữ WARN copy vì lời điều hướng tiếng Việt và thông báo kỹ thuật của app; WARN assets là API404 của server static, pinned là sidebar chủ đích. Các WARN khác giữ mở cho review, không tuyên bố đã sửa/waive.

## Sửa review R160-01 — 12/12/2026

Reviewer Trí phát hiện intro dùng capabilities cache để báo OCR sẵn sàng sau readiness503/offline.
Commit04d0e40 trên PR160 truyền connection.status vào Introduction, chỉ báo xanh khi live ready
và capability OCR ready; phân biệt not_ready/reconnecting. Footer cũng dùng live status.
Không sửa cache capabilities, API/schema, hook polling hoặc write guards.

Hai browser regressions (HTTP doubles) trên head0e2f39e trước sửa:2/2 FAIL đúng stale green,
artifacts local `/private/tmp/ocr-r160/frontend/test-results/r160-red`. Sau sửa04d0e40:2/2 PASS,
retries0; kiểm provider metadata vẫn còn/capabilities không refetch khi mất readiness,
không upload/review write, recovery về ready. Các assertions giữ nguyên qua RED/GREEN.

Đã merge fix theo dependency vào PR161–168, không rebase/forcepush. Head tích hợp kiểm
`c35f491d61a5b0168211f50b91e5b4fd6bc03c0c`:6/6 browser readiness PASS (4 ca draft/no-replay/
owner/cancel cũ +2 regressions mới),113/113 unit, contracts/typecheck/lint/format/build PASS.
PR160 riêng cũng đạt106/106 unit và cùng checks frontend. Bộ browser dùng Vite local15176
với HTTP/session/inference doubles explicit và Playwright clock; không native OCR và không
benchmark. Runtime config ignored chỉ chọn testDir/outputDir/executable/Vite port; giữ
assertions/timeouts/retries0. Artifacts final ở frontend/test-results/r160-final, không đưa Git.

Không chạy lại native/auth/autosave ngoài các ca readiness trong lượt sửa này; kết quả native
ở trên là evidence trước sửa, không gán cho SHA mới. Không chạy lại design gate; OPEN22 vẫn
còn, không tự waiver/resolve hoặc coi đã nghiệm thu thiết kế. Đã sửa mã không thay approval
của Trí; thread R160-01 chờ reviewer xác nhận và CI theo base main trước merge.

package app.worldtv;

/**
 * Asian menu languages: Chinese (Simplified), Japanese, Korean, Hindi, Vietnamese, Thai and Indonesian,
 * in that order. Keys are the English strings used in the code; see {@link I18n}.
 */
final class I18nAsia {
    private I18nAsia() {
    }

    private static void a(String en, String zh, String ja, String ko, String hi, String vi, String th, String id) {
        I18n.a(en, zh, ja, ko, hi, vi, th, id);
    }

    static void load() {
        // ---- Menu and guide
        a("Radio", "电台", "ラジオ", "라디오", "रेडियो", "Radio", "วิทยุ", "Radio");
        a("Favorites", "收藏", "お気に入り", "즐겨찾기", "पसंदीदा", "Yêu thích", "รายการโปรด", "Favorit");
        a("Recent", "最近", "最近", "최근", "हाल ही में", "Gần đây", "ล่าสุด", "Terbaru");
        a("Recent is off.\nTurn it on in %s.", "“最近”已关闭。\n请在 %s 中开启。", "履歴はオフになっています。\n%s でオンにできます。", "최근 항목이 꺼져 있습니다.\n%s에서 켜세요.", "“हाल के” बंद है।\nइसे %s में चालू करें।", "Mục Gần đây đang tắt.\nBật trong %s.", "“ล่าสุด” ปิดอยู่\nเปิดได้ที่ %s", "Riwayat dimatikan.\nAktifkan di %s.");
        a("Nothing here yet.\nChannels you watch show up here.", "这里还没有内容。\n你看过的频道会显示在这里。", "まだ何もありません。\n見たチャンネルがここに表示されます。", "아직 아무것도 없습니다.\n시청한 채널이 여기에 표시됩니다.", "यहाँ अभी कुछ नहीं है।\nआप जो चैनल देखेंगे, वे यहाँ दिखेंगे।", "Chưa có gì ở đây.\nKênh bạn xem sẽ hiện ở đây.", "ยังไม่มีอะไรที่นี่\nช่องที่คุณดูจะแสดงที่นี่", "Belum ada apa-apa.\nSaluran yang Anda tonton akan muncul di sini.");
        a("Nothing here yet.\nStations you listen to show up here.", "这里还没有内容。\n你听过的电台会显示在这里。", "まだ何もありません。\n聴いた局がここに表示されます。", "아직 아무것도 없습니다.\n들은 방송국이 여기에 표시됩니다.", "यहाँ अभी कुछ नहीं है।\nआप जो स्टेशन सुनेंगे, वे यहाँ दिखेंगे।", "Chưa có gì ở đây.\nĐài bạn nghe sẽ hiện ở đây.", "ยังไม่มีอะไรที่นี่\nสถานีที่คุณฟังจะแสดงที่นี่", "Belum ada apa-apa.\nStasiun yang Anda dengarkan akan muncul di sini.");
        a("Recently played", "最近播放", "最近再生した数", "최근 재생", "हाल ही में चलाए गए", "Đã phát gần đây", "เล่นล่าสุด", "Baru diputar");
        a("How many to remember, for TV and for radio", "电视和电台各记住多少个", "テレビとラジオそれぞれ何件覚えるか", "TV와 라디오 각각 몇 개를 기억할지", "टीवी और रेडियो, दोनों के लिए कितने याद रखें", "Ghi nhớ bao nhiêu, cho TV và cho radio", "จำไว้กี่รายการ ทั้งทีวีและวิทยุ", "Berapa yang diingat, untuk TV dan radio");
        a("Clear recently played", "清除最近播放", "最近再生した履歴を消去", "최근 재생 기록 지우기", "हाल के चलाए गए साफ़ करें", "Xóa danh sách phát gần đây", "ล้างรายการเล่นล่าสุด", "Hapus yang baru diputar");
        a("Removes %d recently played channels and stations", "移除 %d 个最近播放的频道和电台", "最近再生したチャンネルと局 %d 件を消去します", "최근 재생한 채널 및 방송국 %d개를 지웁니다", "हाल में चलाए गए %d चैनल और स्टेशन हटाता है", "Xóa %d kênh và đài đã phát gần đây", "ลบช่องและสถานีที่เล่นล่าสุด %d รายการ", "Menghapus %d saluran dan stasiun yang baru diputar");
        a("Nothing played yet", "还没有播放记录", "まだ再生していません", "아직 재생한 항목이 없습니다", "अभी तक कुछ नहीं चलाया", "Chưa phát gì", "ยังไม่ได้เล่นอะไร", "Belum ada yang diputar");
        a("Clear recent searches", "清除最近搜索", "最近の検索を消去", "최근 검색 지우기", "हाल की खोजें साफ़ करें", "Xóa tìm kiếm gần đây", "ล้างการค้นหาล่าสุด", "Hapus pencarian terbaru");
        a("Removes %d recent TV and radio searches", "移除 %d 条最近的电视和电台搜索", "テレビとラジオの最近の検索 %d 件を消去します", "최근 TV 및 라디오 검색 %d개를 지웁니다", "%d हाल की टीवी और रेडियो खोजें हटाता है", "Xóa %d tìm kiếm TV và radio gần đây", "ลบการค้นหาทีวีและวิทยุล่าสุด %d รายการ", "Menghapus %d pencarian TV dan radio terbaru");
        a("No recent searches", "没有最近搜索", "最近の検索はありません", "최근 검색 없음", "कोई हाल की खोज नहीं", "Không có tìm kiếm gần đây", "ไม่มีการค้นหาล่าสุด", "Tidak ada pencarian terbaru");
        a("Recent searches cleared", "已清除最近搜索", "最近の検索を消去しました", "최근 검색을 지웠습니다", "हाल की खोजें साफ़ कर दी गईं", "Đã xóa tìm kiếm gần đây", "ล้างการค้นหาล่าสุดแล้ว", "Pencarian terbaru dihapus");
        a("Clear all", "全部清除", "すべて消去", "모두 지우기", "सब साफ़ करें", "Xóa tất cả", "ล้างทั้งหมด", "Hapus semua");
        a("Clear all recent searches?", "清除所有最近搜索？", "最近の検索をすべて消去しますか？", "최근 검색을 모두 지울까요?", "सभी हाल की खोजें साफ़ करें?", "Xóa tất cả tìm kiếm gần đây?", "ล้างการค้นหาล่าสุดทั้งหมดหรือไม่", "Hapus semua pencarian terbaru?");
        a("Lists", "列表", "リスト", "목록", "सूचियाँ", "Danh sách", "รายการ", "Daftar");
        a("What's shown", "显示内容", "表示する内容", "표시할 항목", "क्या दिखे", "Nội dung hiển thị", "สิ่งที่แสดง", "Yang ditampilkan");
        a("Watching", "观看", "視聴", "시청", "देखते समय", "Khi xem", "การรับชม", "Menonton");
        a("Changing channels", "切换频道", "チャンネル切り替え", "채널 변경", "चैनल बदलना", "Đổi kênh", "การเปลี่ยนช่อง", "Ganti saluran");
        a("Channel lists", "频道列表", "チャンネルリスト", "채널 목록", "चैनल सूचियाँ", "Danh sách kênh", "รายการช่อง", "Daftar saluran");
        a("Clear data", "清除数据", "データを消去", "데이터 지우기", "डेटा साफ़ करें", "Xóa dữ liệu", "ล้างข้อมูล", "Hapus data");
        a("Change station", "切换电台", "局を変更", "방송국 변경", "स्टेशन बदलें", "Đổi đài", "เปลี่ยนสถานี", "Ganti stasiun");
        a("All languages", "所有语言", "すべての言語", "모든 언어", "सभी भाषाएँ", "Tất cả ngôn ngữ", "ทุกภาษา", "Semua bahasa");
        a("Same as the menus", "与菜单相同", "メニューと同じ", "메뉴와 같음", "मेनू जैसी", "Giống menu", "เหมือนเมนู", "Sama dengan menu");
        a("Remove", "移除", "削除", "삭제", "हटाएँ", "Xóa", "ลบ", "Hapus");
        a("Remove “%s” from recent searches?", "从最近搜索中移除“%s”？", "「%s」を最近の検索から削除しますか？", "최근 검색에서 “%s”을(를) 삭제할까요?", "हाल की खोजों से “%s” हटाएँ?", "Xóa “%s” khỏi tìm kiếm gần đây?", "ลบ “%s” ออกจากการค้นหาล่าสุดหรือไม่", "Hapus “%s” dari pencarian terbaru?");
        a("Recently played cleared", "已清除最近播放", "最近再生した履歴を消去しました", "최근 재생 기록을 지웠습니다", "हाल के चलाए गए साफ़ कर दिए गए", "Đã xóa danh sách phát gần đây", "ล้างรายการเล่นล่าสุดแล้ว", "Riwayat terbaru dihapus");
        a("Globe", "地球仪", "地球儀", "지구본", "ग्लोब", "Quả địa cầu", "ลูกโลก", "Globe");
        a("Popular worldwide", "全球热门", "世界で人気", "전 세계 인기", "दुनिया भर में लोकप्रिय", "Phổ biến toàn cầu", "ยอดนิยมทั่วโลก", "Populer di dunia");
        a("Settings", "设置", "設定", "설정", "सेटिंग", "Cài đặt", "การตั้งค่า", "Setelan");
        a("Refresh channel list", "刷新频道列表", "チャンネル一覧を更新", "채널 목록 새로고침", "चैनल सूची रीफ़्रेश करें", "Làm mới danh sách kênh", "รีเฟรชรายการช่อง", "Segarkan daftar saluran");
        a("Refresh stations", "刷新电台", "局一覧を更新", "방송국 새로고침", "स्टेशन रीफ़्रेश करें", "Làm mới đài", "รีเฟรชสถานี", "Segarkan stasiun");
        a("Other / unsorted", "其他 / 未分类", "その他 / 未分類", "기타 / 미분류", "अन्य / बिना श्रेणी", "Khác / chưa phân loại", "อื่นๆ / ไม่ได้จัดหมวด", "Lainnya / tanpa kategori");
        a("Type a name…", "输入名称…", "名前を入力…", "이름 입력…", "नाम लिखें…", "Nhập tên…", "พิมพ์ชื่อ…", "Ketik nama…");
        a("Nothing playing", "没有在播放", "再生していません", "재생 중인 항목 없음", "कुछ नहीं चल रहा", "Không có gì đang phát", "ไม่มีอะไรกำลังเล่น", "Tidak ada yang diputar");
        a("Pick a channel", "选择一个频道", "チャンネルを選んでください", "채널을 선택하세요", "कोई चैनल चुनें", "Chọn một kênh", "เลือกช่อง", "Pilih saluran");
        a("OK  ·  play in the preview", "OK  ·  在预览中播放", "OK  ·  プレビューで再生", "OK  ·  미리보기에서 재생", "OK  ·  प्रीव्यू में चलाएं", "OK  ·  phát ở khung xem trước", "OK  ·  เล่นในหน้าต่างตัวอย่าง", "OK  ·  putar di pratinjau");
        a("Hold ▲  ·  jump to the TV / Radio switch", "按住 ▲  ·  跳到电视 / 电台切换", "▲ 長押し  ·  テレビ / ラジオ切替へ", "▲ 길게 누르기  ·  TV / 라디오 전환으로 이동", "▲ दबाए रखें  ·  टीवी / रेडियो स्विच पर जाएं", "Giữ ▲  ·  đến nút chuyển TV / Radio", "กด ▲ ค้าง  ·  ไปที่สวิตช์ทีวี / วิทยุ", "Tahan ▲  ·  ke pengalih TV / Radio");
        a("▶ / OK again  ·  watch full screen", "▶ / 再按 OK  ·  全屏观看", "▶ / もう一度 OK  ·  全画面で見る", "▶ / OK 한 번 더  ·  전체 화면으로 보기", "▶ / OK दोबारा  ·  फ़ुल स्क्रीन में देखें", "▶ / OK lần nữa  ·  xem toàn màn hình", "▶ / กด OK อีกครั้ง  ·  ดูแบบเต็มจอ", "▶ / OK lagi  ·  tonton layar penuh");
        a("◀  list", "◀  列表", "◀  一覧", "◀  목록", "◀  सूची", "◀  danh sách", "◀  รายการ", "◀  daftar");
        a("Last 14 days", "最近 14 天", "過去 14 日間", "최근 14일", "पिछले 14 दिन", "14 ngày qua", "14 วันที่ผ่านมา", "14 hari terakhir");
        a("Habits", "习惯", "習慣", "습관", "आदतें", "Thói quen", "พฤติกรรม", "Kebiasaan");
        a("Current streak", "当前连续天数", "現在の連続日数", "현재 연속 기록", "मौजूदा सिलसिला", "Chuỗi ngày hiện tại", "ต่อเนื่องปัจจุบัน", "Rangkaian saat ini");
        a("Longest streak", "最长连续天数", "最長連続日数", "최장 연속 기록", "सबसे लंबा सिलसिला", "Chuỗi ngày dài nhất", "ต่อเนื่องนานที่สุด", "Rangkaian terpanjang");
        a("Daily average", "每日平均", "1 日の平均", "하루 평균", "दैनिक औसत", "Trung bình mỗi ngày", "เฉลี่ยต่อวัน", "Rata-rata harian");
        a("on days you tune in", "按收看或收听的日子计算", "視聴した日の平均", "시청하거나 청취한 날 기준", "जिन दिनों आपने देखा या सुना", "vào những ngày bạn xem hoặc nghe", "ในวันที่คุณดูหรือฟัง", "pada hari Anda menonton atau mendengarkan");
        a("%d days", "%d 天", "%d 日", "%d일", "%d दिन", "%d ngày", "%d วัน", "%d hari");
        a("1 day", "1 天", "1 日", "1일", "1 दिन", "1 ngày", "1 วัน", "1 hari");
        a("TV and radio", "电视和电台", "テレビとラジオ", "TV와 라디오", "टीवी और रेडियो", "TV và radio", "ทีวีและวิทยุ", "TV dan radio");
        a("TV", "电视", "テレビ", "TV", "टीवी", "TV", "ทีวี", "TV");
        a("Countries explored", "探索过的国家", "訪れた国", "탐험한 국가", "खोजे गए देश", "Quốc gia đã khám phá", "ประเทศที่สำรวจแล้ว", "Negara yang dijelajahi");
        a("OK to see them on the globe", "按 OK 在地球仪上查看", "OK で地球儀に表示", "OK를 눌러 지구본에서 보기", "ग्लोब पर देखने के लिए OK", "Nhấn OK để xem trên quả địa cầu", "กด OK เพื่อดูบนลูกโลก", "OK untuk melihatnya di globe");
        a("Your %d in WorldTV", "你的 %d 年 WorldTV", "あなたの %d 年の WorldTV", "나의 %d년 WorldTV", "WorldTV पर आपका %d", "Năm %d của bạn trên WorldTV", "ปี %d ของคุณบน WorldTV", "%d Anda di WorldTV");
        a("Time tuned in", "收看收听时长", "視聴時間", "시청·청취 시간", "देखने-सुनने का समय", "Thời gian xem và nghe", "เวลาที่ดูและฟัง", "Waktu menonton dan mendengar");
        a("Days you tuned in", "收看收听天数", "視聴した日数", "시청·청취한 날", "जिन दिनों आपने देखा-सुना", "Số ngày bạn xem và nghe", "จำนวนวันที่ดูและฟัง", "Hari Anda menonton atau mendengar");
        a("Month by month", "按月统计", "月ごと", "월별", "महीने-दर-महीने", "Theo từng tháng", "รายเดือน", "Per bulan");
        a("Busiest month", "最活跃的月份", "最も多かった月", "가장 활발한 달", "सबसे व्यस्त महीना", "Tháng sôi nổi nhất", "เดือนที่ดูมากที่สุด", "Bulan tersibuk");
        a("Busiest day", "最活跃的一天", "最も多かった日", "가장 활발한 날", "सबसे व्यस्त दिन", "Ngày sôi nổi nhất", "วันที่ดูมากที่สุด", "Hari tersibuk");
        a("Streams that failed most", "最常失败的频道", "失敗の多かった配信", "가장 자주 실패한 스트림", "सबसे ज़्यादा विफल स्ट्रीम", "Luồng lỗi nhiều nhất", "สตรีมที่ล้มเหลวบ่อยที่สุด", "Siaran yang paling sering gagal");
        a("Data used", "流量使用", "データ使用量", "데이터 사용량", "डेटा उपयोग", "Dữ liệu đã dùng", "ข้อมูลที่ใช้", "Data digunakan");
        a("Today", "今天", "今日", "오늘", "आज", "Hôm nay", "วันนี้", "Hari ini");
        a("This month", "本月", "今月", "이번 달", "इस महीने", "Tháng này", "เดือนนี้", "Bulan ini");
        a("Total", "总计", "合計", "전체", "कुल", "Tổng cộng", "ทั้งหมด", "Total");
        a("Failed %d of %d tries", "%2$d 次中失败 %1$d 次", "%2$d 回中 %1$d 回失敗", "%2$d번 중 %1$d번 실패", "%2$d में से %1$d बार विफल", "Lỗi %d trên %d lần thử", "ล้มเหลว %d จาก %d ครั้ง", "Gagal %d dari %d percobaan");
        a("BACK  ·  back to Stats", "返回  ·  回到统计", "戻る  ·  統計に戻る", "뒤로  ·  통계로 돌아가기", "BACK  ·  आंकड़ों पर लौटें", "QUAY LẠI  ·  về Thống kê", "BACK  ·  กลับไปที่สถิติ", "KEMBALI  ·  ke Statistik");
        a("BACK  ·  close", "返回  ·  关闭", "戻る  ·  閉じる", "뒤로  ·  닫기", "BACK  ·  बंद करें", "QUAY LẠI  ·  đóng", "BACK  ·  ปิด", "KEMBALI  ·  tutup");
        a("Countries you've tuned in to", "你收看收听过的国家", "視聴した国", "시청·청취한 국가", "जिन देशों को आपने देखा-सुना", "Các quốc gia bạn đã xem hoặc nghe", "ประเทศที่คุณเคยดูหรือฟัง", "Negara yang pernah Anda tonton atau dengar");
        a("Hide streams that failed", "隐藏播放失败的频道", "再生に失敗した配信を隠す", "실패한 스트림 숨기기", "विफल स्ट्रीम छिपाएँ", "Ẩn các luồng bị lỗi", "ซ่อนสตรีมที่เล่นไม่ได้", "Sembunyikan siaran yang gagal");
        a("Channels and stations that didn't play the last time", "上次无法播放的频道和电台", "前回再生できなかったチャンネルと局", "지난번 재생되지 않은 채널과 방송국", "पिछली बार न चलने वाले चैनल और स्टेशन", "Kênh và đài không phát được lần trước", "ช่องและสถานีที่เล่นไม่ได้ครั้งล่าสุด", "Saluran dan stasiun yang gagal diputar terakhir kali");
        a("Skip failed streams for", "播放失败的频道跳过时长", "失敗した配信をスキップする期間", "실패한 스트림 건너뛰는 기간", "विफल स्ट्रीम इतने समय छोड़ें", "Bỏ qua luồng bị lỗi trong", "ข้ามสตรีมที่ล้มเหลวเป็นเวลา", "Lewati siaran yang gagal selama");
        a("How long a channel or station that didn't play is passed over before it's tried again", "无法播放的频道或电台被跳过多久后再次尝试", "再生できなかったチャンネルや局を、再び試すまでスキップする期間", "재생되지 않은 채널이나 방송국을 다시 시도하기 전까지 건너뛰는 기간", "न चलने वाला चैनल या स्टेशन फिर आज़माने से पहले कितने समय तक छोड़ा जाए", "Thời gian bỏ qua kênh hoặc đài không phát được trước khi thử lại", "ระยะเวลาที่ข้ามช่องหรือสถานีที่เล่นไม่ได้ก่อนลองใหม่", "Berapa lama saluran atau stasiun yang gagal diputar dilewati sebelum dicoba lagi");
        a("Forever", "永久", "無期限", "영구", "हमेशा", "Mãi mãi", "ตลอดไป", "Selamanya");
        a("That channel isn't working. Trying another…", "该频道无法播放，正在换一个…", "このチャンネルは再生できません。別のチャンネルを試しています…", "이 채널은 재생되지 않습니다. 다른 채널을 시도하는 중…", "यह चैनल नहीं चल रहा। दूसरा आज़मा रहे हैं…", "Kênh này không phát được. Đang thử kênh khác…", "ช่องนี้เล่นไม่ได้ กำลังลองช่องอื่น…", "Saluran ini tidak berfungsi. Mencoba yang lain…");
        a("That station isn't working. Trying another…", "该电台无法播放，正在换一个…", "この局は再生できません。別の局を試しています…", "이 방송국은 재생되지 않습니다. 다른 방송국을 시도하는 중…", "यह स्टेशन नहीं चल रहा। दूसरा आज़मा रहे हैं…", "Đài này không phát được. Đang thử đài khác…", "สถานีนี้เล่นไม่ได้ กำลังลองสถานีอื่น…", "Stasiun ini tidak berfungsi. Mencoba yang lain…");
        a("All countries", "所有国家", "すべての国", "모든 국가", "सभी देश", "Tất cả quốc gia", "ทุกประเทศ", "Semua negara");
        a("Any", "任意", "すべて", "전체", "कोई भी", "Bất kỳ", "ทั้งหมด", "Semua");
        a("◀ ▶ / hold ▲ ▼  jump by letter", "◀ ▶ / 按住 ▲ ▼  按字母跳转", "◀ ▶ / ▲ ▼ 長押し  頭文字で移動", "◀ ▶ / ▲ ▼ 길게 누르기  첫 글자로 이동", "◀ ▶ / ▲ ▼ दबाए रखें  अक्षर से जाएँ", "◀ ▶ / giữ ▲ ▼  nhảy theo chữ cái", "◀ ▶ / กด ▲ ▼ ค้าง  ข้ามตามตัวอักษร", "◀ ▶ / tahan ▲ ▼  lompat per huruf");
        a("OK  select  ·  BACK  cancel", "OK  选择  ·  返回  取消", "OK  選択  ·  戻る  キャンセル", "OK  선택  ·  뒤로  취소", "OK  चुनें  ·  BACK  रद्द करें", "OK  chọn  ·  QUAY LẠI  hủy", "OK  เลือก  ·  BACK  ยกเลิก", "OK  pilih  ·  KEMBALI  batal");
        a("Broadcast language", "广播语言", "放送言語", "방송 언어", "प्रसारण भाषा", "Ngôn ngữ phát sóng", "ภาษาที่ออกอากาศ", "Bahasa siaran");
        a("Skip broken channels while surfing", "换台时自动跳过无法播放的频道", "切替時に再生できないチャンネルをスキップ", "채널 탐색 시 재생 안 되는 채널 건너뛰기", "बदलते समय न चलने वाले चैनल छोड़ें", "Tự động bỏ qua kênh lỗi khi chuyển kênh", "ข้ามช่องที่เล่นไม่ได้อัตโนมัติขณะเปลี่ยนช่อง", "Lewati saluran rusak saat mengganti saluran");
        a("When changing channels with ▲ / ▼, automatically try the next one if a stream fails", "用 ▲ / ▼ 换台时，若频道无法播放则自动跳到下一个", "▲ / ▼ で切り替えた際、再生できなければ次を試します", "▲ / ▼로 채널을 바꿀 때 재생에 실패하면 다음 채널로 이동", "▲ / ▼ से चैनल बदलते समय विफल होने पर अगला आज़माएँ", "Khi đổi kênh bằng ▲ / ▼, tự động thử kênh tiếp theo nếu lỗi", "เมื่อเปลี่ยนช่องด้วย ▲ / ▼ ให้ลองช่องถัดไปอัตโนมัติหากเล่นไม่ได้", "Saat mengganti saluran dengan ▲ / ▼, otomatis coba berikutnya jika gagal");
        a("That channel isn't working. Skipping to next…", "该频道无法播放，正在跳到下一个…", "このチャンネルは再生できません。次へ進みます…", "이 채널은 재생되지 않습니다. 다음으로 건너뛰는 중…", "यह चैनल नहीं चल रहा। अगले पर जा रहे हैं…", "Kênh này không phát được. Đang chuyển kênh tiếp…", "ช่องนี้เล่นไม่ได้ กำลังข้ามไปช่องถัดไป…", "Saluran ini tidak berfungsi. Melompat ke berikutnya…");
        a("That station isn't working. Skipping to next…", "该电台无法播放，正在跳到下一个…", "この局は再生できません。次へ進みます…", "이 방송국은 재생되지 않습니다. 다음으로 건너뛰는 중…", "यह स्टेशन नहीं चल रहा। अगले पर जा रहे हैं…", "Đài này không phát được. Đang chuyển đài tiếp…", "สถานีนี้เล่นไม่ได้ กำลังข้ามไปสถานีถัดไป…", "Stasiun ini tidak berfungsi. Melompat ke berikutnya…");
        a("Sleep timer", "睡眠定时", "スリープタイマー", "취침 타이머", "स्लीप टाइमर", "Hẹn giờ tắt", "ตั้งเวลาปิด", "Pengatur waktu tidur");
        a("Automatically stop playback after a set time", "到时间后自动停止播放", "指定時間後に自動で再生を停止します", "설정한 시간 후 자동으로 재생을 중지합니다", "तय समय के बाद प्लेबैक अपने आप बंद करें", "Tự động dừng phát sau khoảng thời gian đã chọn", "หยุดเล่นอัตโนมัติเมื่อครบเวลาที่กำหนด", "Hentikan pemutaran secara otomatis setelah waktu tertentu");
        a("%d min left", "剩余 %d 分钟", "残り %d 分", "%d분 남음", "%d मिनट बाकी", "Còn %d phút", "เหลืออีก %d นาที", "Tersisa %d mnt");
        a("Sleep timer off", "睡眠定时已关闭", "スリープタイマー オフ", "취침 타이머 꺼짐", "स्लीप टाइमर बंद", "Đã tắt hẹn giờ", "ปิดตัวตั้งเวลาแล้ว", "Pengatur waktu mati");
        a("Sleep timer: %d min", "睡眠定时：%d 分钟", "スリープタイマー: %d 分", "취침 타이머: %d분", "स्लीप टाइमर: %d मिनट", "Hẹn giờ tắt: %d phút", "ตั้งเวลาปิด: %d นาที", "Pengatur waktu: %d mnt");
        a("Sleep timer: stopping in 1 minute", "睡眠定时：1 分钟后停止", "スリープタイマー: あと 1 分で停止", "취침 타이머: 1분 후 중지", "स्लीप टाइमर: 1 मिनट में बंद होगा", "Hẹn giờ: sẽ dừng sau 1 phút", "ตั้งเวลาปิด: จะหยุดในอีก 1 นาที", "Pengatur waktu: berhenti dalam 1 menit");
        a("Sleep timer ended  ·  press OK or Play to resume", "定时已结束  ·  按 OK 或播放键继续播放", "タイマーが終了しました  ·  OK または再生ボタンで再開", "취침 타이머 종료  ·  OK 또는 재생 버튼을 눌러 재개", "स्लीप टाइमर पूरा हुआ  ·  चलाने के लिए OK या Play दबाएँ", "Đã hết giờ hẹn  ·  nhấn OK hoặc nút Phát để phát lại", "หมดเวลาแล้ว  ·  กด OK หรือปุ่มเล่นเพื่อเล่นต่อ", "Waktu habis  ·  tekan OK atau Play untuk melanjutkan");
        a("OK  choose  ·  ◀ or BACK  go back", "OK  选择  ·  ◀ 或返回  上一级", "OK  選択  ·  ◀ または戻る  前の画面", "OK  선택  ·  ◀ 또는 뒤로  이전 화면", "OK  चुनें  ·  ◀ या BACK  पीछे जाएँ", "OK  chọn  ·  ◀ hoặc QUAY LẠI  màn hình trước", "OK  เลือก  ·  ◀ หรือ BACK  ย้อนกลับ", "OK  pilih  ·  ◀ atau KEMBALI  layar sebelumnya");
        a("Previous channel", "上一个频道", "前のチャンネル", "이전 채널", "पिछला चैनल", "Kênh trước", "ช่องก่อนหน้า", "Saluran sebelumnya");
        a("Previous station", "上一个电台", "前の局", "이전 방송국", "पिछला स्टेशन", "Đài trước", "สถานีก่อนหน้า", "Stasiun sebelumnya");
        a("No previous station yet", "还没有上一个电台", "前の局はまだありません", "이전 방송국이 아직 없습니다", "अभी कोई पिछला स्टेशन नहीं है", "Chưa có đài trước đó", "ยังไม่มีสถานีก่อนหน้า", "Belum ada stasiun sebelumnya");
        a("No previous channel yet", "还没有上一个频道", "前のチャンネルはまだありません", "이전 채널이 아직 없습니다", "अभी कोई पिछला चैनल नहीं है", "Chưa có kênh trước đó", "ยังไม่มีช่องก่อนหน้า", "Belum ada saluran sebelumnya");
        a("OK  ·  play something from this list", "OK  ·  从此列表随机播放", "OK  ·  この一覧からランダムに再生", "OK  ·  이 목록에서 무작위 재생", "OK  ·  इस सूची से कुछ भी चलाएँ", "OK  ·  phát ngẫu nhiên từ danh sách này", "OK  ·  เล่นแบบสุ่มจากรายการนี้", "OK  ·  putar acak dari daftar ini");
        a("Groups", "分组", "グループ", "그룹", "समूह", "Nhóm", "กลุ่ม", "Grup");
        a("New group", "新建分组", "新しいグループ", "새 그룹", "नया समूह", "Nhóm mới", "กลุ่มใหม่", "Grup baru");
        a("Group name", "分组名称", "グループ名", "그룹 이름", "समूह का नाम", "Tên nhóm", "ชื่อกลุ่ม", "Nama grup");
        a("Open in multi-view", "在多画面中打开", "マルチビューで開く", "멀티뷰로 열기", "मल्टी-व्यू में खोलें", "Mở trong đa màn hình", "เปิดแบบหลายจอ", "Buka di multi-view");
        a("Edit", "编辑", "編集", "편집", "बदलें", "Sửa", "แก้ไข", "Edit");
        a("Rename", "重命名", "名前を変更", "이름 바꾸기", "नाम बदलें", "Đổi tên", "เปลี่ยนชื่อ", "Ganti nama");
        a("Delete", "删除", "削除", "삭제", "हटाएँ", "Xóa", "ลบ", "Hapus");
        a("Delete the group “%s”?", "删除分组“%s”？", "グループ「%s」を削除しますか？", "그룹 “%s”을(를) 삭제할까요?", "समूह “%s” हटाएँ?", "Xóa nhóm “%s”?", "ลบกลุ่ม “%s” หรือไม่", "Hapus grup “%s”?");
        a("A group with this name already exists", "已有同名分组", "同じ名前のグループがあります", "같은 이름의 그룹이 이미 있습니다", "इस नाम का समूह पहले से है", "Đã có nhóm trùng tên này", "มีกลุ่มชื่อนี้อยู่แล้ว", "Grup dengan nama ini sudah ada");
        a("Added to %s", "已添加到 %s", "%s に追加しました", "%s에 추가했습니다", "%s में जोड़ा गया", "Đã thêm vào %s", "เพิ่มใน %s แล้ว", "Ditambahkan ke %s");
        a("Removed from %s", "已从 %s 移除", "%s から削除しました", "%s에서 삭제했습니다", "%s से हटाया गया", "Đã bỏ khỏi %s", "ลบออกจาก %s แล้ว", "Dihapus dari %s");
        a("Not in a group", "不在任何分组中", "グループに入っていません", "그룹에 없음", "किसी समूह में नहीं", "Chưa ở trong nhóm nào", "ไม่อยู่ในกลุ่มใด", "Tidak ada di grup");
        a("No groups yet.\nHold OK on a channel to add it to one.", "还没有分组。\n在频道上按住 OK 即可添加到分组。", "グループはまだありません。\nチャンネルで OK を長押しすると追加できます。", "아직 그룹이 없습니다.\n채널에서 OK를 길게 누르면 그룹에 추가됩니다.", "अभी कोई समूह नहीं।\nकिसी चैनल को जोड़ने के लिए उस पर OK दबाए रखें।", "Chưa có nhóm nào.\nGiữ OK trên một kênh để thêm vào nhóm.", "ยังไม่มีกลุ่ม\nกด OK ค้างที่ช่องเพื่อเพิ่มลงในกลุ่ม", "Belum ada grup.\nTahan OK pada saluran untuk menambahkannya ke grup.");
        a("No groups yet.\nHold OK on a station to add it to one.", "还没有分组。\n在电台上按住 OK 即可添加到分组。", "グループはまだありません。\n局で OK を長押しすると追加できます。", "아직 그룹이 없습니다.\n방송국에서 OK를 길게 누르면 그룹에 추가됩니다.", "अभी कोई समूह नहीं।\nकिसी स्टेशन को जोड़ने के लिए उस पर OK दबाए रखें।", "Chưa có nhóm nào.\nGiữ OK trên một đài để thêm vào nhóm.", "ยังไม่มีกลุ่ม\nกด OK ค้างที่สถานีเพื่อเพิ่มลงในกลุ่ม", "Belum ada grup.\nTahan OK pada stasiun untuk menambahkannya ke grup.");
        a("This group is empty.\nHold OK on a channel to add it to a group.", "此分组为空。\n在频道上按住 OK 即可添加到分组。", "このグループは空です。\nチャンネルで OK を長押しすると追加できます。", "이 그룹은 비어 있습니다.\n채널에서 OK를 길게 누르면 그룹에 추가됩니다.", "यह समूह खाली है।\nकिसी चैनल को जोड़ने के लिए उस पर OK दबाए रखें।", "Nhóm này trống.\nGiữ OK trên một kênh để thêm vào nhóm.", "กลุ่มนี้ว่างอยู่\nกด OK ค้างที่ช่องเพื่อเพิ่มลงในกลุ่ม", "Grup ini kosong.\nTahan OK pada saluran untuk menambahkannya ke grup.");
        a("This group is empty.\nHold OK on a station to add it to a group.", "此分组为空。\n在电台上按住 OK 即可添加到分组。", "このグループは空です。\n局で OK を長押しすると追加できます。", "이 그룹은 비어 있습니다.\n방송국에서 OK를 길게 누르면 그룹에 추가됩니다.", "यह समूह खाली है।\nकिसी स्टेशन को जोड़ने के लिए उस पर OK दबाए रखें।", "Nhóm này trống.\nGiữ OK trên một đài để thêm vào nhóm.", "กลุ่มนี้ว่างอยู่\nกด OK ค้างที่สถานีเพื่อเพิ่มลงในกลุ่ม", "Grup ini kosong.\nTahan OK pada stasiun untuk menambahkannya ke grup.");
        a("Hold OK  ·  add to or remove from a group", "按住 OK  ·  添加到分组或从中移除", "OK 長押し  ·  グループに追加・削除", "OK 길게 누르기  ·  그룹에 추가 또는 제거", "OK दबाए रखें  ·  समूह में जोड़ें या हटाएं", "Giữ OK  ·  thêm vào hoặc xóa khỏi nhóm", "กด OK ค้าง  ·  เพิ่มลงในกลุ่มหรือนำออก", "Tahan OK  ·  tambah ke atau hapus dari grup");
        a("Delete all groups", "删除所有分组", "すべてのグループを削除", "모든 그룹 삭제", "सभी समूह हटाएँ", "Xóa tất cả nhóm", "ลบกลุ่มทั้งหมด", "Hapus semua grup");
        a("No groups", "没有分组", "グループはありません", "그룹 없음", "कोई समूह नहीं", "Không có nhóm nào", "ไม่มีกลุ่ม", "Tidak ada grup");
        a("All groups deleted", "已删除所有分组", "すべてのグループを削除しました", "모든 그룹을 삭제했습니다", "सभी समूह हटा दिए गए", "Đã xóa tất cả nhóm", "ลบกลุ่มทั้งหมดแล้ว", "Semua grup dihapus");
        a("The first %d of %d channels", "前 %d 个频道，共 %d 个", "最初の %d チャンネル（全 %d）", "처음 %d개 채널 (전체 %d개)", "%2$d में से पहले %1$d चैनल", "%d kênh đầu trong %d kênh", "%d ช่องแรกจาก %d ช่อง", "%d saluran pertama dari %d");
        a("Time, busiest month, top channels and more", "时长、最活跃的月份、最常看的频道等", "視聴時間、最も多かった月、よく見たチャンネルなど", "시간, 가장 활발한 달, 많이 본 채널 등", "समय, सबसे व्यस्त महीना, सबसे ज़्यादा देखे चैनल और बहुत कुछ", "Thời gian, tháng sôi nổi nhất, kênh xem nhiều và hơn nữa", "เวลา เดือนที่ดูมากที่สุด ช่องที่ดูบ่อย และอื่น ๆ", "Waktu, bulan tersibuk, saluran teratas, dan lainnya");
        a("didn't work last time", "上次无法播放", "前回は再生できませんでした", "지난번에 재생되지 않음", "पिछली बार नहीं चला", "lần trước không phát được", "ครั้งก่อนเล่นไม่ได้", "terakhir kali tidak berfungsi");
        a("Switch stream", "切换播放源", "ストリームを切り替え", "스트림 전환", "स्ट्रीम बदलें", "Đổi nguồn phát", "สลับสตรีม", "Ganti sumber siaran");
        a("%d streams. They can show different programs.", "共 %d 个播放源，播放的节目可能不同。", "ストリームが %d 件あります。番組が異なる場合があります。", "스트림 %d개. 방송 내용이 서로 다를 수 있습니다.", "%d स्ट्रीम। इनमें अलग-अलग कार्यक्रम हो सकते हैं।", "%d nguồn phát. Có thể phát các chương trình khác nhau.", "มี %d สตรีม อาจฉายรายการต่างกัน", "%d sumber siaran. Programnya bisa berbeda.");
        a("Audio track", "音轨", "音声トラック", "오디오 트랙", "ऑडियो ट्रैक", "Rãnh âm thanh", "แทร็กเสียง", "Trek audio");
        a("Track %d", "音轨 %d", "トラック %d", "트랙 %d", "ट्रैक %d", "Rãnh %d", "แทร็ก %d", "Trek %d");
        a("Watch up to 4 channels at once", "最多同时观看 4 个频道", "最大 4 つのチャンネルを同時に視聴", "최대 4개 채널을 동시에 시청", "एक साथ अधिकतम 4 चैनल देखें", "Xem tối đa 4 kênh cùng lúc", "รับชมพร้อมกันได้สูงสุด 4 ช่อง", "Tonton hingga 4 saluran sekaligus");
        a("◀ ▲ ▼ ▶  pick stream", "◀ ▲ ▼ ▶  切换画面", "◀ ▲ ▼ ▶  画面を選択", "◀ ▲ ▼ ▶  화면 이동", "◀ ▲ ▼ ▶  स्ट्रीम चुनें", "◀ ▲ ▼ ▶  chọn khung", "◀ ▲ ▼ ▶  เลือกหน้าจอ", "◀ ▲ ▼ ▶  pilih layar");
        a("Layout", "布局", "レイアウト", "레이아웃", "लेआउट", "Bố cục", "เค้าโครง", "Tata letak");
        a("Grid", "网格", "グリッド", "격자", "ग्रिड", "Lưới", "ตาราง", "Kisi");
        a("Focus", "聚焦", "フォーカス", "집중", "फ़ोकस", "Tiêu điểm", "โฟกัส", "Fokus");
        a("Put in main view", "设为主画面", "メインに表示", "주 화면으로 표시", "मुख्य स्क्रीन पर दिखाएँ", "Đưa lên màn hình chính", "แสดงเป็นจอหลัก", "Jadikan layar utama");
        a("Add stream", "添加频道", "ストリームを追加", "스트림 추가", "स्ट्रीम जोड़ें", "Thêm kênh", "เพิ่มช่อง", "Tambah siaran");
        a("%d of %d streams", "%d / %d 个频道", "%d / %d 画面", "%d / %d개 스트림", "%2$d में से %1$d स्ट्रीम", "%d / %d kênh", "%d จาก %d ช่อง", "%d dari %d siaran");
        a("Remove this stream", "移除此频道", "この画面を閉じる", "이 스트림 닫기", "यह स्ट्रीम हटाएँ", "Đóng kênh này", "ปิดช่องนี้", "Hapus siaran ini");
        a("%d streams", "%d 个播放源", "ストリーム %d 件", "스트림 %d개", "%d स्ट्रीम", "%d nguồn phát", "%d สตรีม", "%d sumber siaran");
        a("No more channels available", "没有更多可用频道", "これ以上チャンネルがありません", "더 이상 채널이 없습니다", "और कोई चैनल उपलब्ध नहीं है", "Không còn kênh nào khác", "ไม่มีช่องเพิ่มเติม", "Tidak ada saluran lagi");
        a("Change channel", "更换频道", "チャンネルを変更", "채널 변경", "चैनल बदलें", "Đổi kênh", "เปลี่ยนช่อง", "Ganti saluran");
        a("OK  change stream", "OK  更换频道", "OK  チャンネル変更", "OK  스트림 변경", "OK  चैनल बदलें", "OK  đổi kênh", "OK  เปลี่ยนช่อง", "OK  ganti siaran");
        a("OK or BACK  close", "OK 或 返回  关闭", "OK または 戻る  閉じる", "OK 또는 뒤로  닫기", "OK या BACK  बंद करें", "OK hoặc QUAY LẠI  đóng", "OK หรือ BACK  ปิด", "OK atau KEMBALI  tutup");
        a("Hold OK  options", "按住 OK  选项", "OK 長押し  オプション", "OK 길게  옵션", "OK दबाएँ  विकल्प", "Giữ OK  tùy chọn", "กด OK ค้าง  ตัวเลือก", "Tahan OK  opsi");
        a("◀ ▶  switch tab  ·  OK  select  ·  BACK  go back", "◀ ▶  切换标签  ·  OK  选择  ·  返回  上一级", "◀ ▶  タブ切替  ·  OK  選択  ·  戻る  前の画面", "◀ ▶  탭 전환  ·  OK  선택  ·  뒤로  이전 화면", "◀ ▶  टैब बदलें  ·  OK  चुनें  ·  BACK  पीछे जाएँ", "◀ ▶  đổi tab  ·  OK  chọn  ·  QUAY LẠI  màn hình trước", "◀ ▶  สลับแท็บ  ·  OK  เลือก  ·  BACK  ย้อนกลับ", "◀ ▶  ganti tab  ·  OK  pilih  ·  KEMBALI  layar sebelumnya");
        a("Random", "随机", "ランダム", "무작위", "रैंडम", "Ngẫu nhiên", "สุ่ม", "Acak");
        a("BACK  back, streams kept", "返回  返回，画面保留", "戻る  戻る（画面はそのまま）", "뒤로  돌아가기, 화면 유지", "BACK  वापस, स्ट्रीम बनी रहें", "QUAY LẠI  quay lại, giữ các luồng", "BACK  กลับ, สตรีมยังอยู่", "KEMBALI  kembali, stream tetap");
        a("Companion website", "配套网页", "連携ウェブページ", "연동 웹페이지", "साथी वेबसाइट", "Trang web đi kèm", "เว็บไซต์คู่หู", "Situs pendamping");
        a("Change settings, add channels, back up and more with a phone or computer", "用手机或电脑更改设置、添加频道、备份等", "スマホやパソコンで設定の変更、チャンネルの追加、バックアップなど", "휴대전화나 컴퓨터로 설정 변경, 채널 추가, 백업 등", "फ़ोन या कंप्यूटर से सेटिंग बदलें, चैनल जोड़ें, बैकअप लें और बहुत कुछ", "Đổi cài đặt, thêm kênh, sao lưu và hơn nữa bằng điện thoại hoặc máy tính", "เปลี่ยนการตั้งค่า เพิ่มช่อง สำรองข้อมูล และอื่น ๆ ด้วยโทรศัพท์หรือคอมพิวเตอร์", "Ubah pengaturan, tambah saluran, cadangkan, dan lainnya dengan ponsel atau komputer");
        a("From a phone or computer on your home network", "从家庭网络中的手机或电脑", "ホームネットワーク上のスマホやパソコンから", "홈 네트워크의 휴대폰 또는 컴퓨터에서", "होम नेटवर्क के फ़ोन या कंप्यूटर से", "Từ điện thoại hoặc máy tính trong mạng gia đình", "จากโทรศัพท์หรือคอมพิวเตอร์ในเครือข่ายบ้าน", "Dari ponsel atau komputer di jaringan rumah");
        a("Not connected to a network", "未连接网络", "ネットワークに未接続", "네트워크에 연결되지 않음", "नेटवर्क से जुड़ा नहीं है", "Chưa kết nối mạng", "ไม่ได้เชื่อมต่อเครือข่าย", "Tidak terhubung ke jaringan");
        a("Sync with another TV", "与另一台电视同步", "他のテレビと同期", "다른 TV와 동기화", "दूसरे टीवी से सिंक करें", "Đồng bộ với TV khác", "ซิงค์กับทีวีเครื่องอื่น", "Sinkronkan dengan TV lain");
        a("Copy your setup to or from another TV on your home network", "在家庭网络中的电视之间复制你的设置和列表", "ホームネットワーク上の他のテレビとの間で設定一式をコピー", "홈 네트워크의 다른 TV와 설정을 주고받습니다", "होम नेटवर्क के दूसरे टीवी पर या उससे अपना सेटअप कॉपी करें", "Sao chép thiết lập sang hoặc từ TV khác trong mạng gia đình", "คัดลอกการตั้งค่าไปยังหรือจากทีวีเครื่องอื่นในเครือข่ายบ้าน", "Salin pengaturan Anda ke atau dari TV lain di jaringan rumah");
        a("Looking for other TVs…", "正在查找其他电视…", "他のテレビを探しています…", "다른 TV를 찾는 중…", "दूसरे टीवी खोजे जा रहे हैं…", "Đang tìm TV khác…", "กำลังค้นหาทีวีเครื่องอื่น…", "Mencari TV lain…");
        a("No other TVs found", "未找到其他电视", "他のテレビが見つかりません", "다른 TV를 찾지 못했습니다", "कोई दूसरा टीवी नहीं मिला", "Không tìm thấy TV khác", "ไม่พบทีวีเครื่องอื่น", "TV lain tidak ditemukan");
        a("Open WorldTV on the other TV on your home network.", "请在家庭网络中的另一台电视上打开 WorldTV。", "ホームネットワーク上のもう一台のテレビで WorldTV を開いてください。", "홈 네트워크의 다른 TV에서 WorldTV를 여세요.", "होम नेटवर्क के दूसरे टीवी पर WorldTV खोलें।", "Mở WorldTV trên TV kia trong mạng gia đình.", "เปิด WorldTV บนทีวีอีกเครื่องในเครือข่ายบ้าน", "Buka WorldTV di TV lain di jaringan rumah.");
        a("Scan again", "重新查找", "もう一度探す", "다시 찾기", "फिर से खोजें", "Tìm lại", "ค้นหาอีกครั้ง", "Cari lagi");
        a("Copy from %s to this TV", "从 %s 复制到此电视", "%s からこのテレビにコピー", "%s에서 이 TV로 복사", "%s से इस टीवी पर कॉपी करें", "Sao chép từ %s sang TV này", "คัดลอกจาก %s มายังทีวีนี้", "Salin dari %s ke TV ini");
        a("Send this TV's setup to %s", "将此电视的设置发送到 %s", "このテレビの設定一式を %s に送る", "이 TV의 설정을 %s(으)로 보내기", "इस टीवी का सेटअप %s पर भेजें", "Gửi thiết lập của TV này sang %s", "ส่งการตั้งค่าของทีวีนี้ไปยัง %s", "Kirim pengaturan TV ini ke %s");
        a("The TV that receives it gets the other one's settings, groups, own channels, Recent and stats in place of its own.", "接收方电视的设置、分组、自定义频道、最近播放和统计将被另一台的内容替换。", "受け取る側のテレビの設定・グループ・自分のチャンネル・最近・統計は、もう一方のものに置き換わります。", "받는 TV의 설정, 그룹, 내 채널, 최근 항목, 통계가 상대 TV의 것으로 바뀝니다.", "पाने वाले टीवी की सेटिंग, समूह, अपने चैनल, हाल के और आँकड़े दूसरे टीवी वाले से बदल जाते हैं।", "TV nhận sẽ thay cài đặt, nhóm, kênh riêng, gần đây và thống kê bằng của TV kia.", "ทีวีที่รับจะใช้การตั้งค่า กลุ่ม ช่องของตัวเอง ล่าสุด และสถิติของอีกเครื่องแทนของเดิม", "TV penerima mengganti setelan, grup, saluran sendiri, terbaru, dan statistiknya dengan milik TV lain.");
        a("Waiting for %s…", "正在等待 %s…", "%s の応答を待っています…", "%s 응답 대기 중…", "%s की प्रतीक्षा…", "Đang chờ %s…", "กำลังรอ %s…", "Menunggu %s…");
        a("Choose Allow on that TV.", "请在那台电视上选择“允许”。", "そのテレビで「許可」を選んでください。", "그 TV에서 허용을 선택하세요.", "उस टीवी पर अनुमति दें चुनें।", "Chọn Cho phép trên TV đó.", "เลือกอนุญาตบนทีวีเครื่องนั้น", "Pilih Izinkan di TV itu.");
        a("Replace this TV's setup with the one from %s?", "用 %s 的设置替换此电视的设置？", "このテレビの設定一式を %s のものに置き換えますか？", "이 TV의 설정을 %s의 설정으로 바꿀까요?", "इस टीवी का सेटअप %s वाले से बदलें?", "Thay thiết lập của TV này bằng của %s?", "แทนที่การตั้งค่าของทีวีนี้ด้วยของ %s หรือไม่", "Ganti pengaturan TV ini dengan milik %s?");
        a("Copy this TV's setup to %s?", "将此电视的设置复制到 %s？", "このテレビの設定一式を %s にコピーしますか？", "이 TV의 설정을 %s(으)로 복사할까요?", "इस टीवी का सेटअप %s पर कॉपी करें?", "Sao chép thiết lập của TV này sang %s?", "คัดลอกการตั้งค่าของทีวีนี้ไปยัง %s หรือไม่", "Salin pengaturan TV ini ke %s?");
        a("This TV's settings, groups, own channels, Recent and stats are replaced.", "此电视的设置、分组、自定义频道、最近播放和统计将被替换。", "このテレビの設定・グループ・自分のチャンネル・最近・統計が置き換わります。", "이 TV의 설정, 그룹, 내 채널, 최근 항목, 통계가 바뀝니다.", "इस टीवी की सेटिंग, समूह, अपने चैनल, हाल के और आँकड़े बदल जाएँगे।", "Cài đặt, nhóm, kênh riêng, gần đây và thống kê của TV này sẽ bị thay thế.", "การตั้งค่า กลุ่ม ช่องของตัวเอง ล่าสุด และสถิติของทีวีนี้จะถูกแทนที่", "Setelan, grup, saluran sendiri, terbaru, dan statistik TV ini akan diganti.");
        a("Its settings, groups, own channels, Recent and stats are sent. Nothing changes on this TV.", "将发送其设置、分组、自定义频道、最近播放和统计。此电视不会有任何变化。", "設定・グループ・自分のチャンネル・最近・統計を送ります。このテレビは変わりません。", "설정, 그룹, 내 채널, 최근 항목, 통계를 보냅니다. 이 TV는 바뀌지 않습니다.", "इसकी सेटिंग, समूह, अपने चैनल, हाल के और आँकड़े भेजे जाएँगे। इस टीवी पर कुछ नहीं बदलेगा।", "Cài đặt, nhóm, kênh riêng, gần đây và thống kê sẽ được gửi đi. TV này không thay đổi gì.", "จะส่งการตั้งค่า กลุ่ม ช่องของตัวเอง ล่าสุด และสถิติ ทีวีนี้ไม่มีอะไรเปลี่ยน", "Setelan, grup, saluran sendiri, terbaru, dan statistiknya dikirim. Tidak ada yang berubah di TV ini.");
        a("Allow", "允许", "許可", "허용", "अनुमति दें", "Cho phép", "อนุญาต", "Izinkan");
        a("Decline", "拒绝", "拒否", "거부", "अस्वीकार करें", "Từ chối", "ปฏิเสธ", "Tolak");
        a("Synced with %s", "已与 %s 同步", "%s と同期しました", "%s와(과) 동기화했습니다", "%s से सिंक हो गया", "Đã đồng bộ với %s", "ซิงค์กับ %s แล้ว", "Tersinkron dengan %s");
        a("%s declined", "%s 已拒绝", "%s で拒否されました", "%s에서 거부했습니다", "%s ने अस्वीकार किया", "%s đã từ chối", "%s ปฏิเสธ", "%s menolak");
        a("No answer from %s", "%s 没有回应", "%s から応答がありません", "%s에서 응답이 없습니다", "%s से कोई जवाब नहीं", "%s không trả lời", "ไม่มีการตอบรับจาก %s", "Tidak ada jawaban dari %s");
        a("%s is busy. Try again in a minute.", "%s 正忙，请稍后再试。", "%s は使用中です。1 分後にもう一度お試しください。", "%s이(가) 사용 중입니다. 잠시 후 다시 시도하세요.", "%s व्यस्त है। एक मिनट में फिर कोशिश करें।", "%s đang bận. Hãy thử lại sau một phút.", "%s ไม่ว่าง ลองใหม่ในอีกหนึ่งนาที", "%s sedang sibuk. Coba lagi sebentar lagi.");
        a("Couldn't sync with %s", "无法与 %s 同步", "%s と同期できませんでした", "%s와(과) 동기화하지 못했습니다", "%s से सिंक नहीं हो सका", "Không thể đồng bộ với %s", "ซิงค์กับ %s ไม่ได้", "Gagal menyinkronkan dengan %s");
        a("Open this address in a web browser. It works whenever WorldTV is open on this TV:", "在浏览器中打开此地址。只要 WorldTV 在此电视上打开即可使用：", "ブラウザでこのアドレスを開いてください。このテレビで WorldTV を開いていればいつでも使えます：", "브라우저에서 이 주소를 여세요. 이 TV에서 WorldTV가 열려 있으면 언제든지 작동합니다:", "ब्राउज़र में यह पता खोलें। इस टीवी पर WorldTV खुला होने पर यह काम करता है:", "Mở địa chỉ này trong trình duyệt. Dùng được bất cứ khi nào WorldTV đang mở trên TV này:", "เปิดที่อยู่นี้ในเบราว์เซอร์ ใช้ได้ทุกเมื่อที่ WorldTV เปิดอยู่บนทีวีเครื่องนี้:", "Buka alamat ini di browser. Berfungsi kapan pun WorldTV terbuka di TV ini:");
        a("Or scan with a phone", "或用手机扫描", "またはスマホで読み取る", "또는 휴대폰으로 스캔", "या फ़ोन से स्कैन करें", "Hoặc quét bằng điện thoại", "หรือสแกนด้วยโทรศัพท์", "Atau pindai dengan ponsel");
        a("This TV", "这台电视", "このテレビ", "이 TV", "यह टीवी", "TV này", "ทีวีเครื่องนี้", "TV ini");
        a("Close", "关闭", "閉じる", "닫기", "बंद करें", "Đóng", "ปิด", "Tutup");
        a("Couldn't start local backup server", "无法启动本地备份服务", "ローカルサーバーを起動できませんでした", "로컬 백업 서버를 시작할 수 없습니다", "लोकल बैकअप सर्वर शुरू नहीं हो सका", "Không thể khởi động máy chủ sao lưu", "ไม่สามารถเริ่มเซิร์ฟเวอร์สำรองได้", "Gagal memulai server cadangan lokal");
        a("Backup restored", "备份已恢复", "バックアップを復元しました", "백업이 복원되었습니다", "बैकअप रीस्टोर हो गया", "Đã khôi phục sao lưu", "กู้คืนข้อมูลสำรองแล้ว", "Cadangan dipulihkan");
        a("Category", "类别", "カテゴリ", "카테고리", "श्रेणी", "Thể loại", "หมวดหมู่", "Kategori");
        a("All categories", "所有类别", "すべてのカテゴリ", "모든 카테고리", "सभी श्रेणियाँ", "Tất cả thể loại", "ทุกหมวดหมู่", "Semua kategori");
        a("Search, groups, recent, or by country", "搜索、分组、最近或按国家", "検索、グループ、最近、国別", "검색, 그룹, 최근 또는 국가별", "खोजें, समूह, हाल के या देश के अनुसार", "Tìm kiếm, nhóm, gần đây hoặc theo quốc gia", "ค้นหา กลุ่ม ล่าสุด หรือตามประเทศ", "Cari, grup, terbaru, atau per negara");
        a("▲ ▼  scroll", "▲ ▼  滚动", "▲ ▼  スクロール", "▲ ▼  스크롤", "▲ ▼  स्क्रॉल करें", "▲ ▼  cuộn", "▲ ▼  เลื่อน", "▲ ▼  gulir");
        a("Country", "国家/地区", "国", "국가", "देश", "Quốc gia", "ประเทศ", "Negara");
        a("OK to open", "按 OK 打开", "OK で開く", "OK로 열기", "खोलने के लिए OK", "OK để mở", "กด OK เพื่อเปิด", "OK untuk membuka");
        a("1 channel", "1 个频道", "1 チャンネル", "채널 1개", "1 चैनल", "1 kênh", "1 ช่อง", "1 saluran");
        a("%d channels", "%d 个频道", "%d チャンネル", "채널 %d개", "%d चैनल", "%d kênh", "%d ช่อง", "%d saluran");
        a("1 station", "1 个电台", "1 局", "방송국 1개", "1 स्टेशन", "1 đài", "1 สถานี", "1 stasiun");
        a("%d stations", "%d 个电台", "%d 局", "방송국 %d개", "%d स्टेशन", "%d đài", "%d สถานี", "%d stasiun");
        a("1 country", "1 个国家/地区", "1 か国", "1개 국가", "1 देश", "1 quốc gia", "1 ประเทศ", "1 negara");
        a("%d countries", "%d 个国家/地区", "%d か国", "%d개 국가", "%d देश", "%d quốc gia", "%d ประเทศ", "%d negara");
        a("loading more…", "正在加载更多…", "さらに読み込み中…", "더 불러오는 중…", "और लोड हो रहे हैं…", "đang tải thêm…", "กำลังโหลดเพิ่ม…", "memuat lagi…");
        a("Other", "其他", "その他", "기타", "अन्य", "Khác", "อื่นๆ", "Lainnya");
        a("Loading…", "正在加载…", "読み込み中…", "불러오는 중…", "लोड हो रहा है…", "Đang tải…", "กำลังโหลด…", "Memuat…");

        // ---- Mode switch
        a("Live TV", "电视直播", "ライブ TV", "실시간 TV", "लाइव टीवी", "TV trực tiếp", "ทีวีสด", "TV langsung");

        // ---- Loading, empty and error messages
        a("TV channels", "电视频道", "テレビチャンネル", "TV 채널", "टीवी चैनल", "Kênh TV", "ช่องทีวี", "Saluran TV");
        a("Loading the channel list…\nThe first launch takes a little longer.", "正在加载频道列表…\n首次启动需要稍长时间。", "チャンネル一覧を読み込み中…\n初回は少し時間がかかります。", "채널 목록을 불러오는 중…\n처음 실행할 때는 조금 더 걸립니다.", "चैनल सूची लोड हो रही है…\nपहली बार थोड़ा ज़्यादा समय लगता है।", "Đang tải danh sách kênh…\nLần đầu mở sẽ lâu hơn một chút.", "กำลังโหลดรายการช่อง…\nการเปิดครั้งแรกจะใช้เวลานานขึ้นเล็กน้อย", "Memuat daftar saluran…\nPembukaan pertama sedikit lebih lama.");
        a("Couldn't load the channel list.", "无法加载频道列表。", "チャンネル一覧を読み込めませんでした。", "채널 목록을 불러올 수 없습니다.", "चैनल सूची लोड नहीं हो सकी।", "Không tải được danh sách kênh.", "โหลดรายการช่องไม่ได้", "Daftar saluran tidak dapat dimuat.");
        a("Check the internet connection, then choose “Refresh channel list”.", "请检查网络连接，然后选择“刷新频道列表”。", "インターネット接続を確認してから「チャンネル一覧を更新」を選んでください。", "인터넷 연결을 확인한 다음 '채널 목록 새로고침'을 선택하세요.", "इंटरनेट कनेक्शन जांचें, फिर “चैनल सूची रीफ़्रेश करें” चुनें।", "Kiểm tra kết nối internet, rồi chọn “Làm mới danh sách kênh”.", "ตรวจสอบการเชื่อมต่ออินเทอร์เน็ต แล้วเลือก “รีเฟรชรายการช่อง”", "Periksa koneksi internet, lalu pilih “Segarkan daftar saluran”.");
        a("Loading radio stations…", "正在加载电台…", "ラジオ局を読み込み中…", "라디오 방송국을 불러오는 중…", "रेडियो स्टेशन लोड हो रहे हैं…", "Đang tải các đài radio…", "กำลังโหลดสถานีวิทยุ…", "Memuat stasiun radio…");
        a("Sorting channels…", "正在整理频道…", "チャンネルを整理中…", "채널 정렬 중…", "चैनल क्रम से लग रहे हैं…", "Đang sắp xếp kênh…", "กำลังจัดเรียงช่อง…", "Mengurutkan saluran…");
        a("Downloading the channel list (%s)…", "正在下载频道列表（%s）…", "チャンネル一覧をダウンロード中（%s）…", "채널 목록 다운로드 중(%s)…", "चैनल सूची डाउनलोड हो रही है (%s)…", "Đang tải danh sách kênh (%s)…", "กำลังดาวน์โหลดรายการช่อง (%s)…", "Mengunduh daftar saluran (%s)…");
        a("No stations found.", "没有找到电台。", "局が見つかりません。", "방송국을 찾을 수 없습니다.", "कोई स्टेशन नहीं मिला।", "Không tìm thấy đài nào.", "ไม่พบสถานี", "Tidak ada stasiun.");
        a("No channels here.", "这里没有频道。", "チャンネルはありません。", "채널이 없습니다.", "यहाँ कोई चैनल नहीं है।", "Không có kênh nào ở đây.", "ไม่มีช่องที่นี่", "Tidak ada saluran di sini.");
        a("No stations here.", "这里没有电台。", "局はありません。", "방송국이 없습니다.", "यहाँ कोई स्टेशन नहीं है।", "Không có đài nào ở đây.", "ไม่มีสถานีที่นี่", "Tidak ada stasiun di sini.");
        a("Couldn't load this list.\nCheck the internet connection and try again.", "无法加载此列表。\n请检查网络连接后重试。", "この一覧を読み込めませんでした。\nインターネット接続を確認してもう一度お試しください。", "이 목록을 불러올 수 없습니다.\n인터넷 연결을 확인하고 다시 시도하세요.", "यह सूची लोड नहीं हो सकी।\nइंटरनेट कनेक्शन जांचकर फिर से कोशिश करें।", "Không tải được danh sách này.\nKiểm tra kết nối internet rồi thử lại.", "โหลดรายการนี้ไม่ได้\nตรวจสอบการเชื่อมต่ออินเทอร์เน็ตแล้วลองอีกครั้ง", "Daftar ini tidak dapat dimuat.\nPeriksa koneksi internet lalu coba lagi.");
        a("No stations match “%s”.", "没有与“%s”匹配的电台。", "「%s」に一致する局はありません。", "'%s'와(과) 일치하는 방송국이 없습니다.", "“%s” से मेल खाता कोई स्टेशन नहीं।", "Không có đài nào khớp với “%s”.", "ไม่มีสถานีที่ตรงกับ “%s”", "Tidak ada stasiun yang cocok dengan “%s”.");
        a("No channels or countries match “%s”.", "没有与“%s”匹配的频道或国家/地区。", "「%s」に一致するチャンネルや国はありません。", "'%s'와(과) 일치하는 채널이나 국가가 없습니다.", "“%s” से मेल खाता कोई चैनल या देश नहीं।", "Không có kênh hay quốc gia nào khớp với “%s”.", "ไม่มีช่องหรือประเทศที่ตรงกับ “%s”", "Tidak ada saluran atau negara yang cocok dengan “%s”.");
        a("Couldn't load the rest of this list", "无法加载列表的其余部分", "一覧の残りを読み込めませんでした", "목록의 나머지를 불러올 수 없습니다", "सूची का बाकी हिस्सा लोड नहीं हो सका", "Không tải được phần còn lại của danh sách", "โหลดรายการที่เหลือไม่ได้", "Sisa daftar tidak dapat dimuat");
        a("Couldn't reach the radio directory", "无法连接电台目录", "ラジオ局の一覧に接続できませんでした", "라디오 디렉터리에 연결할 수 없습니다", "रेडियो डायरेक्टरी से जुड़ नहीं सका", "Không kết nối được danh bạ radio", "เชื่อมต่อไดเรกทอรีวิทยุไม่ได้", "Direktori radio tidak dapat dihubungi");
        a("The channel list is still loading", "频道列表仍在加载", "チャンネル一覧はまだ読み込み中です", "채널 목록을 아직 불러오는 중입니다", "चैनल सूची अभी लोड हो रही है", "Danh sách kênh vẫn đang tải", "รายการช่องยังโหลดอยู่", "Daftar saluran masih dimuat");
        a("The station list is still loading", "电台列表仍在加载", "局の一覧はまだ読み込み中です", "방송국 목록을 아직 불러오는 중입니다", "स्टेशन सूची अभी लोड हो रही है", "Danh sách đài vẫn đang tải", "รายการสถานียังโหลดอยู่", "Daftar stasiun masih dimuat");
        a("Couldn't load the map", "无法加载地图", "地図を読み込めませんでした", "지도를 불러올 수 없습니다", "नक्शा लोड नहीं हो सका", "Không tải được bản đồ", "โหลดแผนที่ไม่ได้", "Peta tidak dapat dimuat");

        // ---- Playback
        a("Trying backup stream %d of %d…", "正在尝试备用源 %d/%d…", "予備のストリーム %d/%d を試しています…", "예비 스트림 %d/%d 시도 중…", "बैकअप स्ट्रीम %d / %d आज़मा रहे हैं…", "Đang thử nguồn dự phòng %d/%d…", "กำลังลองสตรีมสำรอง %d จาก %d…", "Mencoba stream cadangan %d dari %d…");
        a("This channel isn't working right now.\nIt may be offline or blocked in your region.", "此频道暂时无法播放。\n它可能已下线，或在你所在的地区被屏蔽。", "このチャンネルは現在再生できません。\nオフラインか、お住まいの地域でブロックされている可能性があります。", "지금은 이 채널을 재생할 수 없습니다.\n오프라인이거나 지역에서 차단되었을 수 있습니다.", "यह चैनल अभी नहीं चल रहा।\nयह ऑफ़लाइन हो सकता है या आपके क्षेत्र में ब्लॉक हो सकता है।", "Kênh này hiện không hoạt động.\nCó thể kênh đang ngoại tuyến hoặc bị chặn ở khu vực của bạn.", "ช่องนี้ใช้งานไม่ได้ในขณะนี้\nอาจออฟไลน์หรือถูกบล็อกในภูมิภาคของคุณ", "Saluran ini sedang tidak berfungsi.\nMungkin sedang offline atau diblokir di wilayah Anda.");
        a("This station isn't working right now.\nIt may be offline or blocked in your region.", "此电台暂时无法播放。\n它可能已下线，或在你所在的地区被屏蔽。", "この局は現在再生できません。\nオフラインか、お住まいの地域でブロックされている可能性があります。", "지금은 이 방송국을 재생할 수 없습니다.\n오프라인이거나 지역에서 차단되었을 수 있습니다.", "यह स्टेशन अभी नहीं चल रहा।\nयह ऑफ़लाइन हो सकता है या आपके क्षेत्र में ब्लॉक हो सकता है।", "Đài này hiện không hoạt động.\nCó thể đài đang ngoại tuyến hoặc bị chặn ở khu vực của bạn.", "สถานีนี้ใช้งานไม่ได้ในขณะนี้\nอาจออฟไลน์หรือถูกบล็อกในภูมิภาคของคุณ", "Stasiun ini sedang tidak berfungsi.\nMungkin sedang offline atau diblokir di wilayah Anda.");
        a("Press ▲ or ▼ for another one.", "按 ▲ 或 ▼ 换一个。", "▲ か ▼ で別のものに切り替えます。", "▲ 또는 ▼를 눌러 다른 항목으로 바꾸세요.", "दूसरे के लिए ▲ या ▼ दबाएं।", "Nhấn ▲ hoặc ▼ để chọn cái khác.", "กด ▲ หรือ ▼ เพื่อเปลี่ยน", "Tekan ▲ atau ▼ untuk yang lain.");
        a("Paused  ·  press OK or Play to resume", "已暂停  ·  按 OK 或播放键继续", "一時停止中  ·  OK または再生ボタンで再開", "일시정지됨  ·  OK 또는 재생 버튼을 눌러 계속", "रुका हुआ  ·  फिर से चलाने के लिए OK या Play दबाएं", "Đã tạm dừng  ·  nhấn OK hoặc nút Phát để tiếp tục", "หยุดชั่วคราว  ·  กด OK หรือปุ่มเล่นเพื่อเล่นต่อ", "Dijeda  ·  tekan OK atau Play untuk melanjutkan");
        a("Paused  ·  press Play to resume", "已暂停  ·  按播放键继续", "一時停止中  ·  再生ボタンで再開", "일시정지됨  ·  재생 버튼을 눌러 계속", "रुका हुआ  ·  फिर से चलाने के लिए Play दबाएं", "Đã tạm dừng  ·  nhấn nút Phát để tiếp tục", "หยุดชั่วคราว  ·  กดปุ่มเล่นเพื่อเล่นต่อ", "Dijeda  ·  tekan Play untuk melanjutkan");
        a("Stream %d of %d", "源 %d/%d", "ストリーム %d/%d", "스트림 %d/%d", "स्ट्रीम %d / %d", "Nguồn %d/%d", "สตรีม %d จาก %d", "Stream %d dari %d");
        a("▲ ▼  change channel", "▲ ▼  换台", "▲ ▼  チャンネル切替", "▲ ▼  채널 변경", "▲ ▼  चैनल बदलें", "▲ ▼  đổi kênh", "▲ ▼  เปลี่ยนช่อง", "▲ ▼  ganti saluran");
        a("▲ ▼  change station", "▲ ▼  换电台", "▲ ▼  局を切替", "▲ ▼  방송국 변경", "▲ ▼  स्टेशन बदलें", "▲ ▼  đổi đài", "▲ ▼  เปลี่ยนสถานี", "▲ ▼  ganti stasiun");
        a("region-locked", "有地区限制", "地域制限あり", "지역 제한", "क्षेत्र-प्रतिबंधित", "giới hạn khu vực", "จำกัดภูมิภาค", "terkunci wilayah");

        // ---- Multi-view options and stream health
        a("Audio", "音频", "音声", "오디오", "ऑडियो", "Âm thanh", "เสียง", "Audio");
        a("Automatic", "自动", "自動", "자동", "स्वचालित", "Tự động", "อัตโนมัติ", "Otomatis");
        a("Bottom left", "左下", "左下", "왼쪽 아래", "नीचे बाएँ", "Dưới cùng bên trái", "ซ้ายล่าง", "Kiri bawah");
        a("Bottom right", "右下", "右下", "오른쪽 아래", "नीचे दाएँ", "Dưới cùng bên phải", "ขวาล่าง", "Kanan bawah");
        a("Buffer", "缓冲", "バッファ", "버퍼", "बफ़र", "Bộ đệm", "บัฟเฟอร์", "Buffer");
        a("Buffering", "缓冲中", "バッファ中", "버퍼링 중", "बफ़र हो रहा है", "Đang tải đệm", "กำลังบัฟเฟอร์", "Memuat buffer");
        a("Codec", "编解码器", "コーデック", "코덱", "कोडेक", "Codec", "โคเดก", "Kodek");
        a("Dropped frames", "丢帧", "ドロップフレーム", "누락된 프레임", "छूटे फ़्रेम", "Khung hình bị mất", "เฟรมที่ตก", "Frame terlewat");
        a("Hidden", "已隐藏", "非表示", "숨김", "छिपा हुआ", "Đã ẩn", "ซ่อนอยู่", "Tersembunyi");
        a("feed stopped updating", "信号源已停止更新", "配信の更新が止まっています", "피드 업데이트 중단됨", "फ़ीड अपडेट होना बंद हो गया", "nguồn phát đã ngừng cập nhật", "ฟีดหยุดอัปเดตแล้ว", "siaran berhenti diperbarui");
        a("Live delay", "直播延迟", "ライブ遅延", "실시간 지연", "लाइव देरी", "Độ trễ trực tiếp", "ความล่าช้าของไลฟ์", "Jeda siaran");
        a("Paused", "已暂停", "一時停止中", "일시정지됨", "रुका हुआ", "Đã tạm dừng", "หยุดชั่วคราวอยู่", "Dijeda");
        a("Playback details in a corner of the screen", "在屏幕角落显示播放详情", "画面の隅に再生の詳細を表示", "화면 모서리에 재생 정보 표시", "स्क्रीन के कोने में प्लेबैक विवरण", "Chi tiết phát ở góc màn hình", "รายละเอียดการเล่นที่มุมของหน้าจอ", "Detail pemutaran di sudut layar");
        a("Playback error", "播放错误", "再生エラー", "재생 오류", "प्लेबैक त्रुटि", "Lỗi phát", "ข้อผิดพลาดในการเล่น", "Kesalahan pemutaran");
        a("Playing", "播放中", "再生中", "재생 중", "चल रहा है", "Đang phát", "กำลังเล่น", "Diputar");
        a("Quality", "画质", "画質", "화질", "गुणवत्ता", "Chất lượng", "คุณภาพ", "Kualitas");
        a("Shown", "已显示", "表示", "표시", "दिख रहा", "Đang hiện", "แสดงอยู่", "Ditampilkan");
        a("Stream health", "播放状态", "配信の状態", "스트림 상태", "स्ट्रीम की स्थिति", "Tình trạng luồng", "สถานะสตรีม", "Kondisi siaran");
        a("Stream health position", "播放状态的位置", "配信の状態の位置", "스트림 상태 위치", "स्ट्रीम की स्थिति का स्थान", "Vị trí tình trạng luồng", "ตำแหน่งสถานะสตรีม", "Posisi kondisi siaran");
        a("The corner where they appear", "显示的位置", "表示する隅", "표시되는 모서리", "वह कोना जहाँ ये दिखते हैं", "Góc hiển thị", "มุมที่แสดง", "Sudut tempat ditampilkan");
        a("The stream has ended.", "直播已结束。", "配信は終了しました。", "방송이 종료되었습니다.", "स्ट्रीम समाप्त हो गई है।", "Buổi phát đã kết thúc.", "สตรีมจบแล้ว", "Siaran telah berakhir.");
        a("Time buffering", "缓冲时间", "バッファ時間", "버퍼링 시간", "बफ़र समय", "Thời gian tải đệm", "เวลาบัฟเฟอร์", "Waktu buffering");
        a("Top left", "左上", "左上", "왼쪽 위", "ऊपर बाएँ", "Trên cùng bên trái", "ซ้ายบน", "Kiri atas");
        a("Top right", "右上", "右上", "오른쪽 위", "ऊपर दाएँ", "Trên cùng bên phải", "ขวาบน", "Kanan atas");
        a("Video", "视频", "動画", "동영상", "वीडियो", "Video", "วิดีโอ", "Video");
        a("Watch this one full screen", "全屏观看这个", "これを全画面で見る", "이 방송을 전체 화면으로 보기", "इसे फ़ुल स्क्रीन देखें", "Xem luồng này toàn màn hình", "ดูอันนี้แบบเต็มจอ", "Tonton yang ini layar penuh");

        // ---- Search & browse and Settings sections
        a("Search & browse", "搜索和浏览", "検索と閲覧", "검색 및 둘러보기", "खोजें और ब्राउज़ करें", "Tìm kiếm & duyệt", "ค้นหาและเลือกดู", "Cari & jelajahi");
        a("Recent searches", "最近搜索", "最近の検索", "최근 검색", "हाल की खोजें", "Tìm kiếm gần đây", "การค้นหาล่าสุด", "Pencarian terbaru");
        a("About & updates", "关于和更新", "情報とアップデート", "정보 및 업데이트", "परिचय और अपडेट", "Giới thiệu & cập nhật", "เกี่ยวกับและอัปเดต", "Tentang & pembaruan");
        a("Other TVs", "其他电视", "ほかのテレビ", "다른 TV", "दूसरे टीवी", "TV khác", "ทีวีเครื่องอื่น", "TV lain");
        a("Sync & data", "同步和数据", "同期とデータ", "동기화 및 데이터", "सिंक और डेटा", "Đồng bộ & dữ liệu", "ซิงก์และข้อมูล", "Sinkronisasi & data");
        a("Hold OK  ·  remove", "长按 OK  ·  移除", "OK 長押し  ·  削除", "OK 길게  ·  삭제", "OK दबाए रखें  ·  हटाएँ", "Giữ OK  ·  xóa", "กด OK ค้าง  ·  ลบ", "Tahan OK  ·  hapus");
        a("◀ ▶  ·  other filters", "◀ ▶  ·  其他筛选", "◀ ▶  ·  他の絞り込み", "◀ ▶  ·  다른 필터", "◀ ▶  ·  अन्य फ़िल्टर", "◀ ▶  ·  bộ lọc khác", "◀ ▶  ·  ตัวกรองอื่น", "◀ ▶  ·  filter lain");
        a("OK  ·  choose", "OK  ·  选择", "OK  ·  選ぶ", "OK  ·  선택", "OK  ·  चुनें", "OK  ·  chọn", "OK  ·  เลือก", "OK  ·  pilih");

        // ---- Globe
        a("Pick a country", "选择国家/地区", "国を選んでください", "국가를 선택하세요", "कोई देश चुनें", "Chọn một quốc gia", "เลือกประเทศ", "Pilih negara");
        a("◀ ▲ ▼ ▶  next country", "◀ ▲ ▼ ▶  下一个国家/地区", "◀ ▲ ▼ ▶  次の国", "◀ ▲ ▼ ▶  다음 국가", "◀ ▲ ▼ ▶  अगला देश", "◀ ▲ ▼ ▶  quốc gia kế tiếp", "◀ ▲ ▼ ▶  ประเทศถัดไป", "◀ ▲ ▼ ▶  negara berikutnya");
        a("OK  open   ·   BACK  close", "OK  打开   ·   返回  关闭", "OK  開く   ·   戻る  閉じる", "OK  열기   ·   뒤로  닫기", "OK  खोलें   ·   BACK  बंद करें", "OK  mở   ·   QUAY LẠI  đóng", "OK  เปิด   ·   BACK  ปิด", "OK  buka   ·   KEMBALI  tutup");
        a("Hold ▲  filters", "按住 ▲  筛选", "▲ 長押し  絞り込み", "▲ 길게 누르기  필터", "▲ दबाए रखें  फ़िल्टर", "Giữ ▲  bộ lọc", "กด ▲ ค้างไว้  ตัวกรอง", "Tahan ▲  filter");
        a("▼  back to the globe", "▼  返回地球仪", "▼  地球儀に戻る", "▼  지구본으로 돌아가기", "▼  ग्लोब पर वापस", "▼  quay lại quả địa cầu", "▼  กลับไปที่ลูกโลก", "▼  kembali ke globe");
        a("No channels match these filters", "没有符合这些筛选条件的频道", "この絞り込みに合うチャンネルはありません", "이 필터에 맞는 채널이 없습니다", "इन फ़िल्टर से कोई चैनल मेल नहीं खाता", "Không có kênh nào khớp với bộ lọc này", "ไม่มีช่องที่ตรงกับตัวกรองเหล่านี้", "Tidak ada saluran yang cocok dengan filter ini");
        a("▲ at the top  ·  TV or radio", "在顶部按 ▲  ·  电视或电台", "先頭で ▲  ·  テレビかラジオ", "맨 위에서 ▲  ·  TV 또는 라디오", "सबसे ऊपर ▲  ·  टीवी या रेडियो", "▲ ở đầu danh sách  ·  TV hoặc radio", "กด ▲ ที่ด้านบนสุด  ·  ทีวีหรือวิทยุ", "▲ di paling atas  ·  TV atau radio");
        a("▲ ▼  next country", "▲ ▼  下一个国家/地区", "▲ ▼  次の国", "▲ ▼  다음 국가", "▲ ▼  अगला देश", "▲ ▼  quốc gia kế tiếp", "▲ ▼  ประเทศถัดไป", "▲ ▼  negara berikutnya");
        a("OK  what you played there   ·   BACK  close", "OK  在那里播放过的内容   ·   返回  关闭", "OK  そこで再生したもの   ·   戻る  閉じる", "OK  그곳에서 재생한 항목   ·   뒤로  닫기", "OK  वहाँ क्या चलाया   ·   BACK  बंद करें", "OK  những gì bạn đã phát ở đó   ·   QUAY LẠI  đóng", "OK  สิ่งที่คุณเล่นที่นั่น   ·   BACK  ปิด", "OK  yang Anda putar di sana   ·   KEMBALI  tutup");

        // ---- Settings
        a("On", "开", "オン", "켜짐", "चालू", "Bật", "เปิด", "Aktif");
        a("Off", "关", "オフ", "꺼짐", "बंद", "Tắt", "ปิด", "Nonaktif");
        a("Language", "语言", "言語", "언어", "भाषा", "Ngôn ngữ", "ภาษา", "Bahasa");
        a("Menu language", "菜单语言", "メニューの言語", "메뉴 언어", "मेन्यू की भाषा", "Ngôn ngữ menu", "ภาษาของเมนู", "Bahasa menu");
        a("Language for menus and messages", "菜单和提示使用的语言", "メニューとメッセージの言語", "메뉴와 메시지에 사용할 언어", "मेन्यू और संदेशों की भाषा", "Ngôn ngữ cho menu và thông báo", "ภาษาสำหรับเมนูและข้อความ", "Bahasa untuk menu dan pesan");
        a("Device language", "跟随设备", "デバイスの言語", "기기 언어", "डिवाइस की भाषा", "Ngôn ngữ thiết bị", "ภาษาของอุปกรณ์", "Bahasa perangkat");
        a("Start-up", "启动", "起動時", "시작", "शुरुआत", "Khởi động", "เมื่อเปิดแอป", "Saat dibuka");
        a("The same list, channel, full screen and multi-view as when you left", "列表、频道、全屏和多画面都与离开时相同", "終了時と同じリスト、チャンネル、全画面、マルチビュー", "나갈 때와 같은 목록, 채널, 전체 화면, 멀티뷰", "वही सूची, चैनल, फ़ुल स्क्रीन और मल्टी-व्यू जो छोड़ते समय थे", "Cùng danh sách, kênh, toàn màn hình và đa màn hình như khi bạn thoát", "รายการ ช่อง เต็มจอ และหลายจอเหมือนตอนที่ออก", "Daftar, saluran, layar penuh, dan multi-view yang sama seperti saat keluar");
        a("Where you left off", "上次离开的地方", "前回の続き", "마지막 위치", "जहाँ छोड़ा था", "Nơi bạn dừng", "จากที่ค้างไว้", "Terakhir kali");
        a("Start in", "启动时进入", "起動時のモード", "시작 모드", "किसमें शुरू करें", "Mở ở chế độ", "เริ่มที่", "Mulai di");
        a("Which mode WorldTV opens in", "WorldTV 打开时进入哪种模式", "WorldTV を開いたときのモード", "WorldTV를 열 때의 모드", "WorldTV किस मोड में खुले", "WorldTV mở ở chế độ nào", "WorldTV เปิดในโหมดใด", "Mode saat WorldTV dibuka");
        a("Browsing", "浏览", "ブラウズ", "탐색", "ब्राउज़िंग", "Duyệt", "การเรียกดู", "Menjelajah");
        a("Hide region-locked TV channels", "隐藏有地区限制的电视频道", "地域制限のあるチャンネルを隠す", "지역 제한 TV 채널 숨기기", "क्षेत्र-प्रतिबंधित टीवी चैनल छिपाएं", "Ẩn kênh TV giới hạn khu vực", "ซ่อนช่องทีวีที่จำกัดภูมิภาค", "Sembunyikan saluran TV yang terkunci wilayah");
        a("Channels marked as working only in some countries", "仅在部分国家/地区可播放的频道", "一部の国でのみ視聴できるチャンネル", "일부 국가에서만 볼 수 있는 채널", "ऐसे चैनल जो कुछ ही देशों में चलते हैं", "Kênh chỉ xem được ở một số quốc gia", "ช่องที่ดูได้เฉพาะบางประเทศ", "Saluran yang hanya berfungsi di beberapa negara");
        a("Playback", "播放", "再生", "재생", "प्लेबैक", "Phát", "การเล่น", "Pemutaran");
        a("Even volume", "音量均衡", "音量の均一化", "균일한 음량", "एक समान आवाज़", "Âm lượng đồng đều", "ระดับเสียงสม่ำเสมอ", "Volume merata");
        a("Evens out loud and quiet channels and stations", "让各频道和电台的音量保持一致", "チャンネルや局ごとの音量差をそろえます", "채널과 방송국 사이의 음량 차이를 맞춥니다", "चैनलों और स्टेशनों की तेज़ और धीमी आवाज़ बराबर करता है", "Cân bằng kênh và đài to hay nhỏ tiếng", "ปรับช่องและสถานีที่เสียงดังหรือเบาให้เท่ากัน", "Menyamakan saluran dan stasiun yang keras atau pelan");
        a("Sound in the preview", "预览时播放声音", "プレビューの音声", "미리보기 소리", "प्रीव्यू में आवाज़", "Âm thanh khi xem trước", "เสียงในตัวอย่าง", "Suara di pratinjau");
        a("Turn off to hear sound only in full screen", "关闭后只在全屏时播放声音", "オフにすると全画面のときだけ音が出ます", "끄면 전체 화면에서만 소리가 납니다", "बंद करने पर आवाज़ सिर्फ़ फ़ुल स्क्रीन में आएगी", "Tắt để chỉ nghe âm thanh khi toàn màn hình", "ปิดเพื่อให้มีเสียงเฉพาะตอนเต็มจอ", "Matikan agar suara hanya ada di layar penuh");
        a("Give up on a stream after", "多久后放弃当前源", "ストリームをあきらめるまで", "스트림 대기 시간", "कितनी देर बाद स्ट्रीम छोड़ें", "Bỏ qua nguồn sau", "เลิกรอสตรีมหลังจาก", "Lewati stream setelah");
        a("How long to wait before trying the backup stream", "尝试备用源之前等待多久", "予備のストリームを試すまでの待ち時間", "예비 스트림을 시도하기 전 대기 시간", "बैकअप स्ट्रीम आज़माने से पहले कितना इंतज़ार करें", "Chờ bao lâu trước khi thử nguồn dự phòng", "รอนานเท่าใดก่อนลองสตรีมสำรอง", "Berapa lama menunggu sebelum mencoba stream cadangan");
        a("%d seconds", "%d 秒", "%d 秒", "%d초", "%d सेकंड", "%d giây", "%d วินาที", "%d detik");
        a("Channel info in full screen", "全屏时的频道信息", "全画面でのチャンネル情報", "전체 화면 채널 정보", "फ़ुल स्क्रीन में चैनल जानकारी", "Thông tin kênh khi toàn màn hình", "ข้อมูลช่องขณะเต็มจอ", "Info saluran di layar penuh");
        a("How long the name stays up after changing channel", "换台后名称显示多久", "チャンネル切替後に名前を表示する時間", "채널 변경 후 이름이 표시되는 시간", "चैनल बदलने के बाद नाम कितनी देर दिखे", "Tên kênh hiện bao lâu sau khi đổi kênh", "ชื่อช่องแสดงนานเท่าใดหลังเปลี่ยนช่อง", "Berapa lama nama tampil setelah ganti saluran");
        a("Refresh lists", "刷新列表", "一覧の更新", "목록 새로고침", "सूचियाँ रीफ़्रेश करें", "Làm mới danh sách", "รีเฟรชรายการ", "Segarkan daftar");
        a("How often the TV and radio lists are downloaded again", "电视和电台列表多久重新下载一次", "テレビとラジオの一覧を再ダウンロードする頻度", "TV 및 라디오 목록을 다시 받는 주기", "टीवी और रेडियो सूचियाँ कितनी बार दोबारा डाउनलोड हों", "Bao lâu tải lại danh sách TV và radio", "ดาวน์โหลดรายการทีวีและวิทยุใหม่บ่อยแค่ไหน", "Seberapa sering daftar TV dan radio diunduh ulang");
        a("Every %d hours", "每 %d 小时", "%d 時間ごと", "%d시간마다", "हर %d घंटे", "Mỗi %d giờ", "ทุก %d ชั่วโมง", "Setiap %d jam");
        a("Daily", "每天", "毎日", "매일", "रोज़", "Hằng ngày", "ทุกวัน", "Setiap hari");
        a("Every %d days", "每 %d 天", "%d 日ごと", "%d일마다", "हर %d दिन", "Mỗi %d ngày", "ทุก %d วัน", "Setiap %d hari");
        a("Weekly", "每周", "毎週", "매주", "हर हफ़्ते", "Hằng tuần", "ทุกสัปดาห์", "Setiap minggu");
        a("Refresh lists now", "立即刷新列表", "今すぐ一覧を更新", "지금 목록 새로고침", "अभी सूचियाँ रीफ़्रेश करें", "Làm mới danh sách ngay", "รีเฟรชรายการตอนนี้", "Segarkan daftar sekarang");
        a("Download the latest TV channels and radio stations", "下载最新的电视频道和电台", "最新のテレビチャンネルとラジオ局をダウンロード", "최신 TV 채널과 라디오 방송국 다운로드", "नवीनतम टीवी चैनल और रेडियो स्टेशन डाउनलोड करें", "Tải các kênh TV và đài radio mới nhất", "ดาวน์โหลดช่องทีวีและสถานีวิทยุล่าสุด", "Unduh saluran TV dan stasiun radio terbaru");
        a("Refresh", "刷新", "更新", "새로고침", "रीफ़्रेश", "Làm mới", "รีเฟรช", "Segarkan");
        a("Updating the channel list…", "正在更新频道列表…", "チャンネル一覧を更新中…", "채널 목록 업데이트 중…", "चैनल सूची अपडेट हो रही है…", "Đang cập nhật danh sách kênh…", "กำลังอัปเดตรายการช่อง…", "Memperbarui daftar saluran…");
        a("Updating the stations…", "正在更新电台…", "ラジオ局を更新中…", "방송국 업데이트 중…", "स्टेशन अपडेट हो रहे हैं…", "Đang cập nhật các đài…", "กำลังอัปเดตสถานี…", "Memperbarui stasiun…");
        a("Checking for updates…", "正在检查更新…", "アップデートを確認中…", "업데이트 확인 중…", "अपडेट जांचे जा रहे हैं…", "Đang kiểm tra bản cập nhật…", "กำลังตรวจหาการอัปเดต…", "Memeriksa pembaruan…");
        a("Downloading the update…", "正在下载更新…", "アップデートをダウンロード中…", "업데이트 다운로드 중…", "अपडेट डाउनलोड हो रहा है…", "Đang tải bản cập nhật…", "กำลังดาวน์โหลดการอัปเดต…", "Mengunduh pembaruan…");
        a("Couldn't update the channel list", "无法更新频道列表", "チャンネル一覧を更新できませんでした", "채널 목록을 업데이트할 수 없습니다", "चैनल सूची अपडेट नहीं हो सकी", "Không thể cập nhật danh sách kênh", "อัปเดตรายการช่องไม่ได้", "Tidak dapat memperbarui daftar saluran");
        a("Couldn't update the stations", "无法更新电台", "放送局を更新できませんでした", "방송국을 업데이트할 수 없습니다", "स्टेशन अपडेट नहीं हो सके", "Không thể cập nhật các đài", "อัปเดตสถานีไม่ได้", "Tidak dapat memperbarui stasiun");
        a("Clear", "清除", "消去", "지우기", "साफ़ करें", "Xóa", "ล้าง", "Hapus");
        a("Press OK again", "再按一次 OK", "もう一度 OK を押してください", "OK를 한 번 더 누르세요", "फिर से OK दबाएं", "Nhấn OK lần nữa", "กด OK อีกครั้ง", "Tekan OK lagi");
        a("TV channels: iptv-org, Free-TV and Famelack  ·  Radio: radio-browser.info", "电视频道：iptv-org、Free-TV 和 Famelack  ·  电台：radio-browser.info", "テレビチャンネル：iptv-org、Free-TV、Famelack  ·  ラジオ：radio-browser.info", "TV 채널: iptv-org, Free-TV, Famelack  ·  라디오: radio-browser.info", "टीवी चैनल: iptv-org, Free-TV और Famelack  ·  रेडियो: radio-browser.info", "Kênh TV: iptv-org, Free-TV và Famelack  ·  Radio: radio-browser.info", "ช่องทีวี: iptv-org, Free-TV และ Famelack  ·  วิทยุ: radio-browser.info", "Saluran TV: iptv-org, Free-TV, dan Famelack  ·  Radio: radio-browser.info");
        a("Privacy", "隐私", "プライバシー", "개인정보 보호", "गोपनीयता", "Quyền riêng tư", "ความเป็นส่วนตัว", "Privasi");
        a("No accounts, ads or tracking", "无账号、无广告、无跟踪", "アカウント・広告・追跡なし", "계정, 광고, 추적 없음", "कोई खाता, विज्ञापन या ट्रैकिंग नहीं", "Không tài khoản, quảng cáo hay theo dõi", "ไม่มีบัญชี โฆษณา หรือการติดตาม", "Tanpa akun, iklan, atau pelacakan");
        a("WorldTV collects no data about you.", "WorldTV 不收集任何有关你的数据。", "WorldTV はあなたのデータを収集しません。", "WorldTV는 사용자에 대한 데이터를 수집하지 않습니다.", "WorldTV आपके बारे में कोई डेटा इकट्ठा नहीं करता।", "WorldTV không thu thập dữ liệu nào về bạn.", "WorldTV ไม่เก็บรวบรวมข้อมูลเกี่ยวกับคุณ", "WorldTV tidak mengumpulkan data tentang Anda.");
        a("Kept on this TV", "保存在这台电视上", "このテレビに保存", "이 TV에만 저장", "इसी टीवी पर रहता है", "Lưu trên TV này", "เก็บไว้ในทีวีเครื่องนี้", "Tersimpan di TV ini");
        a("Your settings, groups, own channels, Recent, stats and diagnostics stay here unless you back up, sync or download them.", "你的设置、分组、自己的频道、最近播放、统计和诊断信息都留在这里，除非你备份、同步或下载它们。", "設定、グループ、追加したチャンネル、履歴、統計、診断情報は、バックアップ・同期・ダウンロードしない限りここに残ります。", "설정, 그룹, 내 채널, 최근 항목, 통계, 진단 정보는 백업, 동기화 또는 다운로드하지 않는 한 여기에만 있습니다.", "आपकी सेटिंग, समूह, अपने चैनल, हाल के, आँकड़े और डायग्नोस्टिक यहीं रहते हैं, जब तक आप उनका बैकअप, सिंक या डाउनलोड न करें।", "Cài đặt, nhóm, kênh của bạn, mục gần đây, thống kê và chẩn đoán ở lại đây, trừ khi bạn sao lưu, đồng bộ hoặc tải xuống.", "การตั้งค่า กลุ่ม ช่องของคุณ รายการล่าสุด สถิติ และข้อมูลวินิจฉัยจะอยู่ที่นี่ เว้นแต่คุณจะสำรอง ซิงค์ หรือดาวน์โหลด", "Setelan, grup, saluran sendiri, riwayat, statistik, dan diagnostik tetap di sini kecuali Anda mencadangkan, menyinkronkan, atau mengunduhnya.");
        a("%d hours", "%d 小时", "%d 時間", "%d시간", "%d घंटे", "%d giờ", "%d ชั่วโมง", "%d jam");
        a("Download the guide ahead", "提前下载节目指南", "番組表を先まで取得", "편성표 미리 내려받기", "गाइड पहले से डाउनलोड करें", "Tải trước lịch phát sóng", "ดาวน์โหลดผังรายการล่วงหน้า", "Unduh panduan lebih awal");
        a("How far ahead the Guide lists programs; some channels publish less", "节目指南显示未来多长时间的节目；部分频道发布的较少", "番組表に表示する先の時間。公開期間が短いチャンネルもあります", "편성표에 표시할 앞으로의 시간입니다. 더 짧게 공개하는 채널도 있습니다", "गाइड कितने आगे तक के कार्यक्रम दिखाए; कुछ चैनल कम प्रकाशित करते हैं", "Lịch phát sóng hiển thị trước bao lâu; một số kênh công bố ít hơn", "ผังรายการแสดงล่วงหน้านานเท่าใด บางช่องเผยแพร่น้อยกว่านี้", "Seberapa jauh ke depan Panduan menampilkan acara; beberapa saluran menerbitkan lebih sedikit");
        a("Restore failed streams", "找回播放失败的频道", "失敗した配信を元に戻す", "실패한 스트림 되살리기", "विफल स्ट्रीम वापस लाएँ", "Lấy lại luồng bị lỗi", "นำสตรีมที่ล้มเหลวกลับมา", "Kembalikan siaran yang gagal");
        a("Restore", "找回", "元に戻す", "되살리기", "वापस लाएँ", "Lấy lại", "นำกลับมา", "Kembalikan");
        a("Brings back channels and stations that were skipped or hidden because they failed", "找回因播放失败而被跳过或隐藏的频道和电台", "再生に失敗してスキップまたは非表示になったチャンネルとラジオ局を元に戻します", "재생 실패로 건너뛰거나 숨겨진 채널과 방송국을 되살립니다", "विफल होने से छोड़े या छिपाए गए चैनल और स्टेशन वापस लाता है", "Lấy lại các kênh và đài đã bị bỏ qua hoặc ẩn vì bị lỗi", "นำช่องและสถานีที่ถูกข้ามหรือซ่อนไว้เพราะเล่นไม่ได้กลับมา", "Mengembalikan saluran dan stasiun yang dilewati atau disembunyikan karena gagal");
        a("No failed streams", "没有播放失败的记录", "失敗した配信はありません", "실패한 스트림 없음", "कोई विफल स्ट्रीम नहीं", "Không có luồng bị lỗi", "ไม่มีสตรีมที่ล้มเหลว", "Tidak ada siaran yang gagal");
        a("Failed streams restored", "已找回播放失败的频道", "失敗した配信を元に戻しました", "실패한 스트림을 되살렸습니다", "विफल स्ट्रीम वापस लाई गईं", "Đã lấy lại luồng bị lỗi", "นำสตรีมที่ล้มเหลวกลับมาแล้ว", "Siaran yang gagal dikembalikan");
        a("Guide", "节目指南", "番組表", "편성표", "गाइड", "Lịch phát sóng", "ผังรายการ", "Panduan");
        a("Only streams with a published program guide are listed.", "仅列出已发布节目指南的直播流。", "番組表が公開されているストリームだけを表示します。", "편성표가 공개된 스트림만 표시됩니다.", "केवल वे स्ट्रीम दिखाई जाती हैं जिनकी कार्यक्रम गाइड प्रकाशित है।", "Chỉ liệt kê các luồng có lịch phát sóng được công bố.", "แสดงเฉพาะสตรีมที่มีผังรายการเผยแพร่", "Hanya siaran dengan panduan acara yang dipublikasikan yang ditampilkan.");
        a("Loading the guide…", "正在加载节目指南…", "番組表を読み込み中…", "편성표 불러오는 중…", "गाइड लोड हो रही है…", "Đang tải lịch phát sóng…", "กำลังโหลดผังรายการ…", "Memuat panduan…");
        a("Listings end", "节目表截止", "番組表の最終時刻", "편성표 종료", "कार्यक्रम सूची का अंत", "Lịch phát sóng kết thúc", "สิ้นสุดผังรายการ", "Akhir jadwal");
        a("No channels with a guide right now.", "目前没有带节目指南的频道。", "現在、番組表のあるチャンネルはありません。", "현재 편성표가 있는 채널이 없습니다.", "अभी गाइड वाला कोई चैनल नहीं है।", "Hiện không có kênh nào có lịch phát sóng.", "ขณะนี้ไม่มีช่องที่มีผังรายการ", "Saat ini tidak ada saluran dengan panduan.");
        a("OK again  ·  watch full screen", "再按 OK  ·  全屏观看", "もう一度 OK  ·  全画面で見る", "OK 한 번 더  ·  전체 화면으로 보기", "OK दोबारा  ·  फ़ुल स्क्रीन में देखें", "OK lần nữa  ·  xem toàn màn hình", "กด OK อีกครั้ง  ·  ดูแบบเต็มจอ", "OK lagi  ·  tonton layar penuh");
        a("◀ ▶  ·  earlier or later programs", "◀ ▶  ·  更早或更晚的节目", "◀ ▶  ·  前後の番組", "◀ ▶  ·  이전 또는 다음 프로그램", "◀ ▶  ·  पहले या बाद के कार्यक्रम", "◀ ▶  ·  chương trình trước hoặc sau", "◀ ▶  ·  รายการก่อนหน้าหรือถัดไป", "◀ ▶  ·  acara sebelum atau sesudahnya");
        a("BACK  ·  close the Guide", "返回  ·  关闭节目指南", "戻る  ·  番組表を閉じる", "뒤로  ·  편성표 닫기", "BACK  ·  गाइड बंद करें", "QUAY LẠI  ·  đóng lịch phát sóng", "BACK  ·  ปิดผังรายการ", "KEMBALI  ·  tutup panduan");
        a("Program guide", "节目指南", "番組表", "편성표", "कार्यक्रम गाइड", "Lịch phát sóng", "ผังรายการ", "Panduan acara");
        a("WorldTV downloads listings from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io for the Guide and full-screen channel info.", "WorldTV 从 iptv-org、i.mjh.nz（GitHub 上）和 epg.kanya.io 下载节目表，用于节目指南和全屏频道信息。", "WorldTV は番組表と全画面のチャンネル情報のために iptv-org、i.mjh.nz（GitHub 上）、epg.kanya.io から番組情報を取得します。", "WorldTV는 편성표와 전체 화면 채널 정보를 위해 iptv-org, i.mjh.nz(GitHub), epg.kanya.io에서 편성 정보를 내려받습니다.", "WorldTV गाइड और फ़ुल स्क्रीन चैनल जानकारी के लिए iptv-org, i.mjh.nz (GitHub पर) और epg.kanya.io से कार्यक्रम सूची डाउनलोड करता है।", "WorldTV tải lịch từ iptv-org, i.mjh.nz (trên GitHub) và epg.kanya.io cho lịch phát sóng và thông tin kênh toàn màn hình.", "WorldTV ดาวน์โหลดผังรายการจาก iptv-org, i.mjh.nz (บน GitHub) และ epg.kanya.io สำหรับผังรายการและข้อมูลช่องแบบเต็มจอ", "WorldTV mengunduh jadwal dari iptv-org, i.mjh.nz (di GitHub), dan epg.kanya.io untuk panduan dan info saluran layar penuh.");
        a("Over the internet", "通过互联网", "インターネット経由", "인터넷 연결", "इंटरनेट पर", "Qua internet", "ผ่านอินเทอร์เน็ต", "Melalui internet");
        a("Channel lists come from iptv-org, Free-TV and Famelack (on GitHub) and radio-browser.info, which also receives your radio searches. Streams, logos and song artwork come from their own servers, program guides from GitHub and epg.kanya.io, updates from GitHub. Like any website, they can see your internet address.", "频道列表来自 iptv-org、Free-TV 和 Famelack（GitHub 上）以及 radio-browser.info，后者也会收到你的电台搜索内容。直播源、台标和歌曲封面来自各自的服务器，节目指南来自 GitHub 和 epg.kanya.io，更新来自 GitHub。和任何网站一样，它们能看到你的 IP 地址。", "チャンネル一覧は iptv-org、Free-TV、Famelack（GitHub 上）と radio-browser.info から取得し、ラジオの検索語は後者に送られます。ストリーム、ロゴ、曲のアートワークは各サーバー、番組表は GitHub と epg.kanya.io、更新は GitHub から届きます。一般のウェブサイトと同様、相手には IP アドレスが見えます。", "채널 목록은 iptv-org, Free-TV, Famelack(GitHub) 및 radio-browser.info에서 가져오며, 라디오 검색어는 radio-browser.info로 전송됩니다. 스트림, 로고, 노래 앨범 아트는 각 서버에서, 편성표는 GitHub와 epg.kanya.io에서, 업데이트는 GitHub에서 받습니다. 다른 웹사이트와 마찬가지로 IP 주소를 볼 수 있습니다.", "चैनल सूचियाँ iptv-org, Free-TV, Famelack (GitHub पर) और radio-browser.info से आती हैं; आपकी रेडियो खोजें भी radio-browser.info को जाती हैं। स्ट्रीम, लोगो और गानों की एल्बम आर्ट उनके अपने सर्वर से, कार्यक्रम गाइड GitHub और epg.kanya.io से, अपडेट GitHub से आते हैं। किसी भी वेबसाइट की तरह वे आपका इंटरनेट पता देख सकते हैं।", "Danh sách kênh lấy từ iptv-org, Free-TV, Famelack (trên GitHub) và radio-browser.info, nơi cũng nhận nội dung bạn tìm đài radio. Luồng phát, logo và ảnh bìa bài hát đến từ máy chủ riêng, lịch phát sóng từ GitHub và epg.kanya.io, bản cập nhật từ GitHub. Như mọi trang web, họ có thể thấy địa chỉ internet của bạn.", "รายการช่องมาจาก iptv-org, Free-TV, Famelack (บน GitHub) และ radio-browser.info ซึ่งได้รับคำค้นหาวิทยุของคุณด้วย สตรีม โลโก้ และภาพปกเพลงมาจากเซิร์ฟเวอร์ของแต่ละแห่ง ผังรายการมาจาก GitHub และ epg.kanya.io อัปเดตมาจาก GitHub และเช่นเดียวกับเว็บไซต์ทั่วไป พวกเขาเห็นที่อยู่อินเทอร์เน็ตของคุณได้", "Daftar saluran berasal dari iptv-org, Free-TV, dan Famelack (di GitHub) serta radio-browser.info, yang juga menerima pencarian radio Anda. Stream, logo, dan sampul lagu berasal dari server masing-masing, panduan acara dari GitHub dan epg.kanya.io, pembaruan dari GitHub. Seperti situs web lain, mereka dapat melihat alamat internet Anda.");
        a("On your home network", "在你的家庭网络中", "ホームネットワーク内", "홈 네트워크에서", "आपके घर के नेटवर्क पर", "Trong mạng gia đình", "ในเครือข่ายภายในบ้าน", "Di jaringan rumah Anda");
        a("While WorldTV is open, any device at home can use the companion website: see this TV's name, model, Android version and home network address, see stats and Recent, change settings, add channels and download backups.",
                "WorldTV 打开时，家中的任何设备都可以使用配套网页：查看这台电视的名称、型号、Android 版本和家庭网络地址，查看统计和“最近”、更改设置、添加频道以及下载备份。",
                "WorldTV を開いている間は、家の中のどの機器からも連携ウェブページを使えます：このテレビの名前、機種、Android バージョン、ホームネットワーク上のアドレスの表示、統計と最近の再生の閲覧、設定の変更、チャンネルの追加、バックアップのダウンロード。",
                "WorldTV가 열려 있는 동안 집 안의 모든 기기에서 연동 웹페이지를 사용할 수 있습니다: 이 TV의 이름, 모델, Android 버전, 홈 네트워크 주소 보기, 통계와 최근 항목 보기, 설정 변경, 채널 추가, 백업 다운로드.",
                "WorldTV खुला रहने पर घर का कोई भी डिवाइस साथी वेबसाइट इस्तेमाल कर सकता है: इस टीवी का नाम, मॉडल, Android वर्शन और घर के नेटवर्क का पता देखना, आँकड़े और हाल ही में देखना, सेटिंग बदलना, चैनल जोड़ना और बैकअप डाउनलोड करना।",
                "Khi WorldTV đang mở, mọi thiết bị trong nhà đều dùng được trang web đi kèm: xem tên, kiểu máy, phiên bản Android và địa chỉ trong mạng gia đình của TV này, xem thống kê và Gần đây, đổi cài đặt, thêm kênh và tải bản sao lưu.",
                "ขณะเปิด WorldTV อุปกรณ์ทุกเครื่องในบ้านใช้เว็บไซต์คู่หูได้: ดูชื่อ รุ่น เวอร์ชัน Android และที่อยู่ในเครือข่ายภายในบ้านของทีวีเครื่องนี้ ดูสถิติและรายการล่าสุด เปลี่ยนการตั้งค่า เพิ่มช่อง และดาวน์โหลดข้อมูลสำรอง",
                "Selama WorldTV terbuka, perangkat apa pun di rumah dapat memakai situs pendamping: melihat nama, model, versi Android, dan alamat jaringan rumah TV ini, melihat statistik dan Terbaru, mengubah pengaturan, menambah saluran, dan mengunduh cadangan.");
        a("Other TVs with WorldTV at home can see this TV's name, model and number of groups. They get or replace its setup only after you choose Allow on this TV.",
                "家中其他装有 WorldTV 的电视可以看到这台电视的名称、型号和分组数量。只有在你于这台电视上选择“允许”后，它们才能获取或替换其设置。",
                "家にある WorldTV の入った他のテレビからは、このテレビの名前、機種、グループ数が見えます。このテレビで「許可」を選ぶまで、その設定を受け取ったり置き換えたりすることはできません。",
                "집에 있는 WorldTV가 설치된 다른 TV는 이 TV의 이름, 모델, 그룹 수를 볼 수 있습니다. 이 TV에서 허용을 선택해야만 설정을 받거나 바꿀 수 있습니다.",
                "घर के WorldTV वाले दूसरे टीवी इस टीवी का नाम, मॉडल और समूहों की संख्या देख सकते हैं। वे इसका सेटअप तभी पाते या बदलते हैं जब आप इस टीवी पर अनुमति दें चुनते हैं।",
                "Các TV khác trong nhà có WorldTV có thể thấy tên, kiểu máy và số nhóm của TV này. Chúng chỉ nhận hoặc thay thế thiết lập của nó sau khi bạn chọn Cho phép trên TV này.",
                "ทีวีเครื่องอื่นในบ้านที่มี WorldTV จะเห็นชื่อ รุ่น และจำนวนกลุ่มของทีวีเครื่องนี้ และจะรับหรือแทนที่การตั้งค่าได้หลังจากที่คุณเลือก อนุญาต บนทีวีเครื่องนี้เท่านั้น",
                "TV lain di rumah yang memakai WorldTV dapat melihat nama, model, dan jumlah grup TV ini. TV itu baru menerima atau mengganti pengaturannya setelah Anda memilih Izinkan di TV ini.");
        a("WorldTV hosts no video or audio; it only plays publicly listed streams.", "WorldTV 不托管任何视频或音频，只播放公开列出的直播源。", "WorldTV は動画や音声をホストしていません。公開されているストリームを再生するだけです。", "WorldTV는 영상이나 오디오를 호스팅하지 않으며 공개된 스트림만 재생합니다.", "WorldTV कोई वीडियो या ऑडियो होस्ट नहीं करता; यह सिर्फ़ सार्वजनिक रूप से सूचीबद्ध स्ट्रीम चलाता है।", "WorldTV không lưu trữ video hay âm thanh; ứng dụng chỉ phát các nguồn được công bố công khai.", "WorldTV ไม่ได้โฮสต์วิดีโอหรือเสียง แต่เล่นเฉพาะสตรีมที่เผยแพร่สาธารณะเท่านั้น", "WorldTV tidak menghosting video atau audio; aplikasi ini hanya memutar stream yang tercantum secara publik.");

        // ---- Stats
        a("Stats", "统计", "統計", "통계", "आंकड़े", "Thống kê", "สถิติ", "Statistik");
        a("Time spent watching and listening on this TV", "这台电视上的观看和收听时间", "このテレビでの視聴時間", "이 TV에서 보고 들은 시간", "इस टीवी पर देखने और सुनने का समय", "Thời gian xem và nghe trên TV này", "เวลาที่ดูและฟังบนทีวีเครื่องนี้", "Waktu menonton dan mendengarkan di TV ini");
        a("Watched in total", "总观看时间", "合計視聴時間", "총 시청 시간", "कुल देखा गया", "Tổng thời gian xem", "เวลาดูทั้งหมด", "Total ditonton");
        a("Listened in total", "总收听时间", "合計再生時間", "총 청취 시간", "कुल सुना गया", "Tổng thời gian nghe", "เวลาฟังทั้งหมด", "Total didengarkan");
        a("Last 7 days", "最近 7 天", "過去 7 日間", "최근 7일", "पिछले 7 दिन", "7 ngày qua", "7 วันที่ผ่านมา", "7 hari terakhir");
        a("Channels watched", "看过的频道", "視聴したチャンネル", "시청한 채널", "देखे गए चैनल", "Kênh đã xem", "ช่องที่ดู", "Saluran ditonton");
        a("Stations listened to", "听过的电台", "聴いた局", "들은 방송국", "सुने गए स्टेशन", "Đài đã nghe", "สถานีที่ฟัง", "Stasiun didengarkan");
        a("Most watched channels", "观看最多的频道", "よく見たチャンネル", "가장 많이 본 채널", "सबसे ज़्यादा देखे गए चैनल", "Kênh xem nhiều nhất", "ช่องที่ดูมากที่สุด", "Saluran paling sering ditonton");
        a("Most played stations", "收听最多的电台", "よく聴いた局", "가장 많이 들은 방송국", "सबसे ज़्यादा सुने गए स्टेशन", "Đài nghe nhiều nhất", "สถานีที่ฟังมากที่สุด", "Stasiun paling sering didengarkan");
        a("Top countries", "常看的国家/地区", "よく見た国", "자주 본 국가", "शीर्ष देश", "Quốc gia hàng đầu", "ประเทศยอดนิยม", "Negara teratas");
        a("Nothing yet", "暂无记录", "まだありません", "아직 없음", "अभी कुछ नहीं", "Chưa có gì", "ยังไม่มี", "Belum ada");
        a("%d h %d min", "%d 小时 %d 分钟", "%d 時間 %d 分", "%d시간 %d분", "%d घंटे %d मिनट", "%d giờ %d phút", "%d ชม. %d นาที", "%d jam %d mnt");
        a("%d min", "%d 分钟", "%d 分", "%d분", "%d मिनट", "%d phút", "%d นาที", "%d mnt");
        a("%s s", "%s 秒", "%s 秒", "%s초", "%s से.", "%s giây", "%s วิ", "%s dtk");
        a("%d h", "%d 小时", "%d 時間", "%d시간", "%d घंटे", "%d giờ", "%d ชม.", "%d jam");
        a("%d d", "%d 天", "%d 日", "%d일", "%d दिन", "%d ngày", "%d วัน", "%d hari");
        a("under a minute", "不到 1 分钟", "1 分未満", "1분 미만", "एक मिनट से कम", "dưới một phút", "ไม่ถึงหนึ่งนาที", "kurang dari semenit");
        a("Stats are kept only on this TV.", "统计数据仅保存在这台电视上。", "統計はこのテレビにのみ保存されます。", "통계는 이 TV에만 저장됩니다.", "आंकड़े सिर्फ़ इसी टीवी पर रहते हैं।", "Thống kê chỉ được lưu trên TV này.", "สถิติจะเก็บไว้ในทีวีเครื่องนี้เท่านั้น", "Statistik hanya disimpan di TV ini.");
        a("Clear stats", "清除统计", "統計を消去", "통계 지우기", "आंकड़े साफ़ करें", "Xóa thống kê", "ล้างสถิติ", "Hapus statistik");
        a("Clears all watching and listening times", "清除所有观看和收听时间", "すべての視聴時間を消去します", "모든 시청 및 청취 시간을 지웁니다", "देखने और सुनने का सारा समय मिटाता है", "Xóa toàn bộ thời gian xem và nghe", "ล้างเวลาดูและฟังทั้งหมด", "Menghapus semua waktu menonton dan mendengarkan");
        a("Stats cleared", "统计已清除", "統計を消去しました", "통계를 지웠습니다", "आंकड़े साफ़ कर दिए गए", "Đã xóa thống kê", "ล้างสถิติแล้ว", "Statistik dihapus");

        // ---- Updates
        a("Check for updates", "检查更新", "アップデートを確認", "업데이트 확인", "अपडेट जांचें", "Kiểm tra cập nhật", "ตรวจหาอัปเดต", "Periksa pembaruan");
        a("Installed version: %s", "已安装版本：%s", "インストール済みのバージョン：%s", "설치된 버전: %s", "इंस्टॉल किया गया वर्ज़न: %s", "Phiên bản đã cài: %s", "เวอร์ชันที่ติดตั้ง: %s", "Versi terpasang: %s");
        a("Version %s is available", "有新版本 %s", "バージョン %s が利用できます", "%s 버전을 사용할 수 있습니다", "वर्ज़न %s उपलब्ध है", "Đã có phiên bản %s", "มีเวอร์ชัน %s แล้ว", "Versi %s tersedia");
        a("Check", "检查", "確認", "확인", "जांचें", "Kiểm tra", "ตรวจสอบ", "Periksa");
        a("Checking…", "正在检查…", "確認中…", "확인 중…", "जांच हो रही है…", "Đang kiểm tra…", "กำลังตรวจสอบ…", "Memeriksa…");
        a("Up to date", "已是最新版本", "最新です", "최신 버전", "नवीनतम", "Đã mới nhất", "เป็นเวอร์ชันล่าสุด", "Sudah terbaru");
        a("Downloading…", "正在下载…", "ダウンロード中…", "다운로드 중…", "डाउनलोड हो रहा है…", "Đang tải…", "กำลังดาวน์โหลด…", "Mengunduh…");
        a("Couldn't check", "检查失败", "確認できませんでした", "확인할 수 없음", "जांच नहीं हो सकी", "Không kiểm tra được", "ตรวจสอบไม่ได้", "Gagal memeriksa");
        a("Couldn't install the update", "无法安装更新", "アップデートをインストールできませんでした", "업데이트를 설치할 수 없습니다", "अपडेट इंस्टॉल नहीं हो सका", "Không cài được bản cập nhật", "ติดตั้งอัปเดตไม่ได้", "Pembaruan tidak dapat dipasang");
        a("Try again", "重试", "再試行", "다시 시도", "फिर कोशिश करें", "Thử lại", "ลองอีกครั้ง", "Coba lagi");

        a("Release notes", "更新说明", "リリースノート", "업데이트 내용", "रिलीज़ नोट्स", "Ghi chú phát hành", "รายละเอียดการอัปเดต", "Catatan rilis");
        a("Update available", "有可用更新", "アップデートがあります", "업데이트 가능", "अपडेट उपलब्ध है", "Có bản cập nhật", "มีอัปเดตใหม่", "Pembaruan tersedia");
        a("WorldTV %s is ready to install. You have %s.", "WorldTV %s 可以安装了。当前版本：%s。", "WorldTV %s をインストールできます。現在のバージョン：%s", "WorldTV %s를 설치할 수 있습니다. 현재 버전: %s", "WorldTV %s इंस्टॉल के लिए तैयार है। आपके पास %s है।", "WorldTV %s đã sẵn sàng để cài. Bạn đang dùng %s.", "WorldTV %s พร้อมติดตั้งแล้ว คุณใช้เวอร์ชัน %s", "WorldTV %s siap dipasang. Versi Anda %s.");
        a("Install now", "立即安装", "今すぐインストール", "지금 설치", "अभी इंस्टॉल करें", "Cài ngay", "ติดตั้งเลย", "Pasang sekarang");
        a("Later", "稍后", "後で", "나중에", "बाद में", "Để sau", "ไว้ทีหลัง", "Nanti");

        // ---- My channels / My stations
        a("My channels", "我的频道", "マイチャンネル", "내 채널", "मेरे चैनल", "Kênh của tôi", "ช่องของฉัน", "Saluran saya");
        a("My stations", "我的电台", "マイ局", "내 방송국", "मेरे स्टेशन", "Đài của tôi", "สถานีของฉัน", "Stasiun saya");
        a("Add a channel", "添加频道", "チャンネルを追加", "채널 추가", "चैनल जोड़ें", "Thêm kênh", "เพิ่มช่อง", "Tambah saluran");
        a("Add a station", "添加电台", "局を追加", "방송국 추가", "स्टेशन जोड़ें", "Thêm đài", "เพิ่มสถานี", "Tambah stasiun");
        a("A stream link, or an .m3u playlist to add many at once", "直播源链接，或用 .m3u 播放列表一次添加多个", "ストリームのリンク、または .m3u プレイリストでまとめて追加", "스트림 링크 또는 여러 개를 한 번에 추가하는 .m3u 재생목록", "स्ट्रीम लिंक, या एक साथ कई जोड़ने के लिए .m3u प्लेलिस्ट", "Liên kết luồng, hoặc danh sách .m3u để thêm nhiều kênh cùng lúc", "ลิงก์สตรีม หรือเพลย์ลิสต์ .m3u เพื่อเพิ่มหลายช่องพร้อมกัน", "Tautan stream, atau playlist .m3u untuk menambah banyak sekaligus");
        a("A stream link (.mp3, .aac, .m3u8, .pls, .m3u)", "直播源链接（.mp3、.aac、.m3u8、.pls、.m3u）", "ストリームのリンク（.mp3、.aac、.m3u8、.pls、.m3u）", "스트림 링크(.mp3, .aac, .m3u8, .pls, .m3u)", "स्ट्रीम लिंक (.mp3, .aac, .m3u8, .pls, .m3u)", "Liên kết luồng (.mp3, .aac, .m3u8, .pls, .m3u)", "ลิงก์สตรีม (.mp3, .aac, .m3u8, .pls, .m3u)", "Tautan stream (.mp3, .aac, .m3u8, .pls, .m3u)");
        a("Name (optional)", "名称（可选）", "名前（任意）", "이름(선택 사항)", "नाम (वैकल्पिक)", "Tên (không bắt buộc)", "ชื่อ (ไม่บังคับ)", "Nama (opsional)");
        a("Link (http:// or https://)", "链接（http:// 或 https://）", "リンク（http:// または https://）", "링크(http:// 또는 https://)", "लिंक (http:// या https://)", "Liên kết (http:// hoặc https://)", "ลิงก์ (http:// หรือ https://)", "Tautan (http:// atau https://)");
        a("Save", "保存", "保存", "저장", "सहेजें", "Lưu", "บันทึก", "Simpan");
        a("Cancel", "取消", "キャンセル", "취소", "रद्द करें", "Hủy", "ยกเลิก", "Batal");
        a("Adding…", "正在添加…", "追加中…", "추가하는 중…", "जोड़ा जा रहा है…", "Đang thêm…", "กำลังเพิ่ม…", "Menambahkan…");
        a("Added %s", "已添加：%s", "追加しました：%s", "추가됨: %s", "जोड़ा गया: %s", "Đã thêm: %s", "เพิ่มแล้ว: %s", "Ditambahkan: %s");
        a("Added %d channels", "已添加 %d 个频道", "%d チャンネルを追加しました", "채널 %d개를 추가했습니다", "%d चैनल जोड़े गए", "Đã thêm %d kênh", "เพิ่ม %d ช่องแล้ว", "%d saluran ditambahkan");
        a("Added %d stations", "已添加 %d 个电台", "%d 局を追加しました", "방송국 %d개를 추가했습니다", "%d स्टेशन जोड़े गए", "Đã thêm %d đài", "เพิ่ม %d สถานีแล้ว", "%d stasiun ditambahkan");
        a("Enter a link that starts with http:// or https://", "请输入以 http:// 或 https:// 开头的链接", "http:// または https:// で始まるリンクを入力してください", "http:// 또는 https://로 시작하는 링크를 입력하세요", "http:// या https:// से शुरू होने वाला लिंक डालें", "Nhập liên kết bắt đầu bằng http:// hoặc https://", "ใส่ลิงก์ที่ขึ้นต้นด้วย http:// หรือ https://", "Masukkan tautan yang diawali http:// atau https://");
        a("Couldn't read that link", "无法读取该链接", "そのリンクを読み込めませんでした", "해당 링크를 읽을 수 없습니다", "वह लिंक पढ़ा नहीं जा सका", "Không đọc được liên kết đó", "อ่านลิงก์นั้นไม่ได้", "Tautan itu tidak dapat dibaca");
        a("Removed %s", "已移除：%s", "削除しました：%s", "삭제됨: %s", "हटाया गया: %s", "Đã xóa: %s", "ลบแล้ว: %s", "Dihapus: %s");


        // ---- On-screen key hints
        a("OK  ·  open", "OK  ·  打开", "OK  ·  開く", "OK  ·  열기", "OK  ·  खोलें", "OK  ·  mở", "OK  ·  เปิด", "OK  ·  buka");
        a("▶  ·  go into the list", "▶  ·  进入列表", "▶  ·  一覧へ", "▶  ·  목록으로", "▶  ·  सूची में जाएं", "▶  ·  vào danh sách", "▶  ·  เข้าไปในรายการ", "▶  ·  masuk ke daftar");
        a("BACK  ·  close the menu", "返回  ·  关闭菜单", "戻る  ·  メニューを閉じる", "뒤로  ·  메뉴 닫기", "BACK  ·  मेन्यू बंद करें", "QUAY LẠI  ·  đóng menu", "BACK  ·  ปิดเมนู", "KEMBALI  ·  tutup menu");
        a("▶ or BACK  ·  close the menu", "▶ 或返回  ·  关闭菜单", "▶ または戻る  ·  メニューを閉じる", "▶ 또는 뒤로  ·  메뉴 닫기", "▶ या BACK  ·  मेन्यू बंद करें", "▶ hoặc QUAY LẠI  ·  đóng menu", "▶ หรือ BACK  ·  ปิดเมนู", "▶ atau KEMBALI  ·  tutup menu");
        a("BACK  ·  exit", "返回  ·  退出", "戻る  ·  終了", "뒤로  ·  종료", "BACK  ·  बाहर निकलें", "QUAY LẠI  ·  thoát", "BACK  ·  ออก", "KEMBALI  ·  keluar");
        a("◀  ·  show the menu", "◀  ·  显示菜单", "◀  ·  メニューを表示", "◀  ·  메뉴 표시", "◀  ·  मेन्यू दिखाएं", "◀  ·  hiện menu", "◀  ·  แสดงเมนู", "◀  ·  tampilkan menu");
        a("◀ or BACK  ·  show the menu", "◀ 或返回  ·  显示菜单", "◀ または戻る  ·  メニューを表示", "◀ 또는 뒤로  ·  메뉴 표시", "◀ या BACK  ·  मेन्यू दिखाएं", "◀ hoặc QUAY LẠI  ·  hiện menu", "◀ หรือ BACK  ·  แสดงเมนู", "◀ atau KEMBALI  ·  tampilkan menu");
        a("BACK  ·  show the menu", "返回  ·  显示菜单", "戻る  ·  メニューを表示", "뒤로  ·  메뉴 표시", "BACK  ·  मेन्यू दिखाएं", "QUAY LẠI  ·  hiện menu", "BACK  ·  แสดงเมนู", "KEMBALI  ·  tampilkan menu");
        a("▲ at the top  ·  choose a group", "在顶部按 ▲  ·  选择分组", "先頭で ▲  ·  グループを選択", "맨 위에서 ▲  ·  그룹 선택", "सबसे ऊपर ▲  ·  समूह चुनें", "▲ ở đầu danh sách  ·  chọn nhóm", "▲ ที่บนสุด  ·  เลือกกลุ่ม", "▲ di paling atas  ·  pilih grup");
        a("▲ at the top  ·  go to the filters", "在顶部按 ▲  ·  前往筛选", "先頭で ▲  ·  絞り込みへ", "맨 위에서 ▲  ·  필터로 이동", "सबसे ऊपर ▲  ·  फ़िल्टर पर जाएं", "▲ ở đầu danh sách  ·  đến bộ lọc", "กด ▲ ที่ด้านบนสุด  ·  ไปที่ตัวกรอง", "▲ di paling atas  ·  ke filter");
        a("Hold ▲ ▼  ·  jump by letter", "按住 ▲ ▼  ·  按字母跳转", "▲ ▼ 長押し  ·  頭文字で移動", "▲ ▼ 길게 누르기  ·  첫 글자로 이동", "▲ ▼ दबाए रखें  ·  अक्षर से जाएँ", "Giữ ▲ ▼  ·  nhảy theo chữ cái", "กด ▲ ▼ ค้าง  ·  ข้ามตามตัวอักษร", "Tahan ▲ ▼  ·  lompat per huruf");
        a("Hold OK  ·  remove from this list", "按住 OK  ·  从此列表移除", "OK 長押し  ·  この一覧から削除", "OK 길게 누르기  ·  이 목록에서 삭제", "OK दबाए रखें  ·  इस सूची से हटाएं", "Giữ OK  ·  xóa khỏi danh sách này", "กด OK ค้าง  ·  ลบออกจากรายการนี้", "Tahan OK  ·  hapus dari daftar ini");
        a("◀ ▶  ·  TV or Radio", "◀ ▶  ·  电视或电台", "◀ ▶  ·  テレビかラジオ", "◀ ▶  ·  TV 또는 라디오", "◀ ▶  ·  टीवी या रेडियो", "◀ ▶  ·  TV hoặc Radio", "◀ ▶  ·  ทีวีหรือวิทยุ", "◀ ▶  ·  TV atau Radio");
        a("▶  ·  filters", "▶  ·  筛选", "▶  ·  絞り込み", "▶  ·  필터", "▶  ·  फ़िल्टर", "▶  ·  bộ lọc", "▶  ·  ตัวกรอง", "▶  ·  filter");
        a("▼  ·  back to the menu", "▼  ·  回到菜单", "▼  ·  メニューに戻る", "▼  ·  메뉴로 돌아가기", "▼  ·  मेन्यू पर लौटें", "▼  ·  về menu", "▼  ·  กลับไปที่เมนู", "▼  ·  kembali ke menu");
        a("OK  ·  search", "OK  ·  搜索", "OK  ·  検索", "OK  ·  검색", "OK  ·  खोजें", "OK  ·  tìm kiếm", "OK  ·  ค้นหา", "OK  ·  cari");
        a("Type a name, then ✓ on the keyboard", "输入名称，然后按键盘上的 ✓", "名前を入力して、キーボードの ✓", "이름을 입력한 다음 키보드의 ✓", "नाम लिखें, फिर कीबोर्ड पर ✓", "Nhập tên, rồi nhấn ✓ trên bàn phím", "พิมพ์ชื่อ แล้วกด ✓ บนแป้นพิมพ์", "Ketik nama, lalu ✓ di keyboard");
        a("▼  ·  results", "▼  ·  结果", "▼  ·  結果", "▼  ·  결과", "▼  ·  नतीजे", "▼  ·  kết quả", "▼  ·  ผลลัพธ์", "▼  ·  hasil");


        a("Show captions", "显示字幕", "字幕を表示", "자막 표시", "कैप्शन दिखाएँ", "Hiện phụ đề", "แสดงคำบรรยาย", "Tampilkan teks");
        a("Size", "大小", "サイズ", "크기", "आकार", "Kích thước", "ขนาด", "Ukuran");
        a("Caption text size", "字幕文字大小", "字幕の文字サイズ", "자막 글자 크기", "कैप्शन के अक्षरों का आकार", "Cỡ chữ phụ đề", "ขนาดตัวอักษรคำบรรยาย", "Ukuran huruf teks");
        a("Placement", "位置", "位置", "위치", "स्थान", "Vị trí", "ตำแหน่ง", "Posisi");
        a("Where captions appear", "字幕显示位置", "字幕の表示位置", "자막이 표시되는 위치", "कैप्शन कहाँ दिखें", "Vị trí hiển thị phụ đề", "จุดที่แสดงคำบรรยาย", "Letak tampilan teks");
        a("Top", "顶部", "上", "위쪽", "ऊपर", "Trên", "ด้านบน", "Atas");
        a("Middle", "中间", "中央", "가운데", "बीच में", "Giữa", "ตรงกลาง", "Tengah");
        a("Bottom", "底部", "下", "아래쪽", "नीचे", "Dưới", "ด้านล่าง", "Bawah");
        a("Closed captions", "字幕", "字幕", "자막", "कैप्शन", "Phụ đề", "คำบรรยาย", "Teks");
        a("Shown when a channel includes them", "频道提供字幕时显示", "チャンネルに字幕があるときに表示", "채널에 자막이 있을 때 표시", "जब चैनल में कैप्शन हों तब दिखते हैं", "Hiện khi kênh có phụ đề", "แสดงเมื่อช่องมีคำบรรยาย", "Ditampilkan jika saluran menyediakannya");
        a("Same as the TV", "与电视设置相同", "テレビの設定に合わせる", "TV 설정과 동일", "टीवी की सेटिंग जैसा", "Theo cài đặt TV", "ตามการตั้งค่าทีวี", "Sama dengan TV");
        // ---- TV categories (iptv-org)
        a("Animation", "动画", "アニメ", "애니메이션", "एनिमेशन", "Hoạt hình", "แอนิเมชัน", "Animasi");
        a("Auto", "汽车", "自動車", "자동차", "ऑटो", "Ô tô", "ยานยนต์", "Otomotif");
        a("Business", "财经", "ビジネス", "비즈니스", "बिज़नेस", "Kinh doanh", "ธุรกิจ", "Bisnis");
        a("Classic", "经典", "クラシック", "클래식", "क्लासिक", "Kinh điển", "คลาสสิก", "Klasik");
        a("Comedy", "喜剧", "コメディ", "코미디", "कॉमेडी", "Hài", "ตลก", "Komedi");
        a("Cooking", "美食", "料理", "요리", "कुकिंग", "Nấu ăn", "ทำอาหาร", "Memasak");
        a("Culture", "文化", "文化", "문화", "संस्कृति", "Văn hóa", "วัฒนธรรม", "Budaya");
        a("Documentary", "纪录片", "ドキュメンタリー", "다큐멘터리", "डॉक्यूमेंट्री", "Phim tài liệu", "สารคดี", "Dokumenter");
        a("Education", "教育", "教育", "교육", "शिक्षा", "Giáo dục", "การศึกษา", "Pendidikan");
        a("Entertainment", "娱乐", "エンタメ", "엔터테인먼트", "मनोरंजन", "Giải trí", "บันเทิง", "Hiburan");
        a("Family", "家庭", "ファミリー", "가족", "परिवार", "Gia đình", "ครอบครัว", "Keluarga");
        a("General", "综合", "総合", "종합", "सामान्य", "Tổng hợp", "ทั่วไป", "Umum");
        a("Interactive", "互动", "インタラクティブ", "인터랙티브", "इंटरैक्टिव", "Tương tác", "อินเทอร์แอคทีฟ", "Interaktif");
        a("Kids", "少儿", "キッズ", "어린이", "बच्चे", "Thiếu nhi", "เด็ก", "Anak-anak");
        a("Legislative", "议会", "議会", "의회", "संसद", "Quốc hội", "รัฐสภา", "Parlemen");
        a("Lifestyle", "生活", "ライフスタイル", "라이프스타일", "लाइफ़स्टाइल", "Phong cách sống", "ไลฟ์สไตล์", "Gaya hidup");
        a("Movies", "电影", "映画", "영화", "फ़िल्में", "Phim", "ภาพยนตร์", "Film");
        a("Music", "音乐", "音楽", "음악", "संगीत", "Âm nhạc", "เพลง", "Musik");
        a("News", "新闻", "ニュース", "뉴스", "समाचार", "Tin tức", "ข่าว", "Berita");
        a("Outdoor", "户外", "アウトドア", "아웃도어", "आउटडोर", "Ngoài trời", "กลางแจ้ง", "Alam terbuka");
        a("Public", "公共", "公共放送", "공영", "सार्वजनिक", "Công cộng", "สาธารณะ", "Publik");
        a("Relax", "放松", "リラックス", "휴식", "रिलैक्स", "Thư giãn", "ผ่อนคลาย", "Relaksasi");
        a("Religious", "宗教", "宗教", "종교", "धार्मिक", "Tôn giáo", "ศาสนา", "Religi");
        a("Science", "科学", "科学", "과학", "विज्ञान", "Khoa học", "วิทยาศาสตร์", "Sains");
        a("Series", "电视剧", "ドラマ", "시리즈", "सीरीज़", "Phim bộ", "ซีรีส์", "Serial");
        a("Shop", "购物", "ショッピング", "쇼핑", "शॉपिंग", "Mua sắm", "ช้อปปิ้ง", "Belanja");
        a("Sports", "体育", "スポーツ", "스포츠", "खेल", "Thể thao", "กีฬา", "Olahraga");
        a("Travel", "旅游", "旅行", "여행", "यात्रा", "Du lịch", "ท่องเที่ยว", "Wisata");
        a("Weather", "天气", "天気", "날씨", "मौसम", "Thời tiết", "สภาพอากาศ", "Cuaca");
        a("Woman", "女性", "女性", "여성", "महिलाएँ", "Phụ nữ", "ผู้หญิง", "Wanita");

        // ---- Radio genres
        a("Talk", "谈话", "トーク", "토크", "टॉक", "Trò chuyện", "รายการพูดคุย", "Obrolan");
        a("Pop", "流行", "ポップ", "팝", "पॉप", "Pop", "ป๊อป", "Pop");
        a("Hits & top 40", "热门 & 排行榜", "ヒット & トップ 40", "히트 & 톱 40", "हिट्स और टॉप 40", "Hit & top 40", "เพลงฮิต & ท็อป 40", "Hits & top 40");
        a("Rock", "摇滚", "ロック", "록", "रॉक", "Rock", "ร็อก", "Rock");
        a("Metal", "金属", "メタル", "메탈", "मेटल", "Metal", "เมทัล", "Metal");
        a("Country music", "乡村音乐", "カントリー", "컨트리", "कंट्री संगीत", "Nhạc đồng quê", "คันทรี", "Musik country");
        a("Oldies & classics", "怀旧 & 经典", "懐メロ & 名曲", "올디스 & 클래식", "पुराने गाने और क्लासिक", "Nhạc xưa & kinh điển", "เพลงเก่า & คลาสสิก", "Lagu lawas & klasik");
        a("80s", "80 年代", "80 年代", "80년대", "80 का दशक", "Thập niên 80", "ยุค 80", "80-an");
        a("90s", "90 年代", "90 年代", "90년대", "90 का दशक", "Thập niên 90", "ยุค 90", "90-an");
        a("Dance & electronic", "舞曲 & 电子", "ダンス & エレクトロ", "댄스 & 일렉트로닉", "डांस और इलेक्ट्रॉनिक", "Dance & điện tử", "แดนซ์ & อิเล็กทรอนิก", "Dansa & elektronik");
        a("Hip-hop & rap", "嘻哈 & 说唱", "ヒップホップ & ラップ", "힙합 & 랩", "हिप-हॉप और रैप", "Hip-hop & rap", "ฮิปฮอป & แร็ป", "Hip-hop & rap");
        a("R&B & soul", "R&B & 灵魂乐", "R&B & ソウル", "R&B & 소울", "R&B और सोल", "R&B & soul", "อาร์แอนด์บี & โซล", "R&B & soul");
        a("Jazz", "爵士", "ジャズ", "재즈", "जैज़", "Jazz", "แจ๊ส", "Jazz");
        a("Blues", "布鲁斯", "ブルース", "블루스", "ब्लूज़", "Blues", "บลูส์", "Blues");
        a("Classical", "古典", "クラシック音楽", "클래식 음악", "शास्त्रीय", "Cổ điển", "เพลงคลาสสิก", "Musik klasik");
        a("Latin", "拉丁", "ラテン", "라틴", "लैटिन", "Latin", "ละติน", "Latin");
        a("Reggae", "雷鬼", "レゲエ", "레게", "रेगे", "Reggae", "เร็กเก", "Reggae");
        a("Christian & gospel", "基督教 & 福音", "キリスト教 & ゴスペル", "기독교 & 가스펠", "ईसाई और गॉस्पेल", "Thánh ca & phúc âm", "คริสเตียน & กอสเปล", "Kristen & gospel");
        a("Chill & lounge", "轻松 & 酒廊", "チル & ラウンジ", "칠 & 라운지", "चिल और लाउंज", "Chill & lounge", "ชิล & เลานจ์", "Chill & lounge");
        a("World & folk", "世界 & 民谣", "ワールド & フォーク", "월드 & 포크", "वर्ल्ड और लोक", "Thế giới & dân gian", "เวิลด์ & โฟล์ก", "Dunia & folk");
    }
}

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
        a("Nothing here yet.\nChannels you watch show up here.", "这里还没有内容。\n你看过的频道会显示在这里。", "まだ何もありません。\n見たチャンネルがここに表示されます。", "아직 아무것도 없습니다.\n시청한 채널이 여기에 표시됩니다.", "यहाँ अभी कुछ नहीं है।\nआप जो चैनल देखेंगे, वे यहाँ दिखेंगे।", "Chưa có gì ở đây.\nKênh bạn xem sẽ hiện ở đây.", "ยังไม่มีอะไรที่นี่\nช่องที่คุณดูจะแสดงที่นี่", "Belum ada apa-apa.\nSaluran yang Anda tonton akan muncul di sini.");
        a("Nothing here yet.\nStations you listen to show up here.", "这里还没有内容。\n你听过的电台会显示在这里。", "まだ何もありません。\n聴いた局がここに表示されます。", "아직 아무것도 없습니다.\n들은 방송국이 여기에 표시됩니다.", "यहाँ अभी कुछ नहीं है।\nआप जो स्टेशन सुनेंगे, वे यहाँ दिखेंगे।", "Chưa có gì ở đây.\nĐài bạn nghe sẽ hiện ở đây.", "ยังไม่มีอะไรที่นี่\nสถานีที่คุณฟังจะแสดงที่นี่", "Belum ada apa-apa.\nStasiun yang Anda dengarkan akan muncul di sini.");
        a("Recently played", "最近播放", "最近再生した数", "최근 재생", "हाल ही में चलाए गए", "Đã phát gần đây", "เล่นล่าสุด", "Baru diputar");
        a("How many to remember, for TV and for radio", "电视和电台各记住多少个", "テレビとラジオそれぞれ何件覚えるか", "TV와 라디오 각각 몇 개를 기억할지", "टीवी और रेडियो, दोनों के लिए कितने याद रखें", "Ghi nhớ bao nhiêu, cho TV và cho radio", "จำไว้กี่รายการ ทั้งทีวีและวิทยุ", "Berapa yang diingat, untuk TV dan radio");
        a("Clear recently played", "清除最近播放", "最近再生した履歴を消去", "최근 재생 기록 지우기", "हाल के चलाए गए साफ़ करें", "Xóa danh sách phát gần đây", "ล้างรายการเล่นล่าสุด", "Hapus yang baru diputar");
        a("Removes %d recently played channels and stations", "移除 %d 个最近播放的频道和电台", "最近再生したチャンネルと局 %d 件を消去します", "최근 재생한 채널 및 방송국 %d개를 지웁니다", "हाल में चलाए गए %d चैनल और स्टेशन हटाता है", "Xóa %d kênh và đài đã phát gần đây", "ลบช่องและสถานีที่เล่นล่าสุด %d รายการ", "Menghapus %d saluran dan stasiun yang baru diputar");
        a("Nothing played yet", "还没有播放记录", "まだ再生していません", "아직 재생한 항목이 없습니다", "अभी तक कुछ नहीं चलाया", "Chưa phát gì", "ยังไม่ได้เล่นอะไร", "Belum ada yang diputar");
        a("Recently played cleared", "已清除最近播放", "最近再生した履歴を消去しました", "최근 재생 기록을 지웠습니다", "हाल के चलाए गए साफ़ कर दिए गए", "Đã xóa danh sách phát gần đây", "ล้างรายการเล่นล่าสุดแล้ว", "Riwayat terbaru dihapus");
        a("Search", "搜索", "検索", "검색", "खोजें", "Tìm kiếm", "ค้นหา", "Cari");
        a("Globe", "地球仪", "地球儀", "지구본", "ग्लोब", "Quả địa cầu", "ลูกโลก", "Globe");
        a("Random channel", "随机频道", "ランダムなチャンネル", "무작위 채널", "कोई भी चैनल", "Kênh ngẫu nhiên", "สุ่มช่อง", "Saluran acak");
        a("Random station", "随机电台", "ランダムな局", "무작위 방송국", "कोई भी स्टेशन", "Đài ngẫu nhiên", "สุ่มสถานี", "Stasiun acak");
        a("Popular worldwide", "全球热门", "世界で人気", "전 세계 인기", "दुनिया भर में लोकप्रिय", "Phổ biến toàn cầu", "ยอดนิยมทั่วโลก", "Populer di dunia");
        a("Settings", "设置", "設定", "설정", "सेटिंग", "Cài đặt", "การตั้งค่า", "Setelan");
        a("Refresh channel list", "刷新频道列表", "チャンネル一覧を更新", "채널 목록 새로고침", "चैनल सूची रीफ़्रेश करें", "Làm mới danh sách kênh", "รีเฟรชรายการช่อง", "Segarkan daftar saluran");
        a("Refresh stations", "刷新电台", "局一覧を更新", "방송국 새로고침", "स्टेशन रीफ़्रेश करें", "Làm mới đài", "รีเฟรชสถานี", "Segarkan stasiun");
        a("TV channels by country", "按国家/地区浏览电视频道", "国別のテレビチャンネル", "국가별 TV 채널", "देश के अनुसार टीवी चैनल", "Kênh TV theo quốc gia", "ช่องทีวีตามประเทศ", "Saluran TV per negara");
        a("TV channels by category", "按类别浏览电视频道", "カテゴリ別のテレビチャンネル", "카테고리별 TV 채널", "श्रेणी के अनुसार टीवी चैनल", "Kênh TV theo thể loại", "ช่องทีวีตามหมวดหมู่", "Saluran TV per kategori");
        a("Radio stations by country", "按国家/地区浏览电台", "国別のラジオ局", "국가별 라디오 방송국", "देश के अनुसार रेडियो स्टेशन", "Đài radio theo quốc gia", "สถานีวิทยุตามประเทศ", "Stasiun radio per negara");
        a("Other / unsorted", "其他 / 未分类", "その他 / 未分類", "기타 / 미분류", "अन्य / बिना श्रेणी", "Khác / chưa phân loại", "อื่นๆ / ไม่ได้จัดหมวด", "Lainnya / belum diurutkan");
        a("Type a name…", "输入名称…", "名前を入力…", "이름 입력…", "नाम लिखें…", "Nhập tên…", "พิมพ์ชื่อ…", "Ketik nama…");
        a("Nothing playing", "没有在播放", "再生していません", "재생 중인 항목 없음", "कुछ नहीं चल रहा", "Không có gì đang phát", "ไม่มีอะไรกำลังเล่น", "Tidak ada yang diputar");
        a("Pick a channel", "选择一个频道", "チャンネルを選んでください", "채널을 선택하세요", "कोई चैनल चुनें", "Chọn một kênh", "เลือกช่อง", "Pilih saluran");
        a("OK  ·  play, then full screen", "OK  ·  播放，再按全屏", "OK  ·  再生、もう一度で全画面", "OK  ·  재생, 한 번 더 누르면 전체 화면", "OK  ·  चलाएं, फिर फ़ुल स्क्रीन", "OK  ·  phát, rồi toàn màn hình", "OK  ·  เล่น แล้วเต็มจอ", "OK  ·  putar, lalu layar penuh");
        a("Hold ↑  ·  jump to the TV / Radio switch", "按住 ↑  ·  跳到电视 / 电台切换", "↑ 長押し  ·  テレビ / ラジオ切替へ", "↑ 길게 누르기  ·  TV / 라디오 전환으로 이동", "↑ दबाए रखें  ·  टीवी / रेडियो स्विच पर जाएं", "Giữ ↑  ·  đến nút chuyển TV / Radio", "กด ↑ ค้าง  ·  ไปที่สวิตช์ทีวี / วิทยุ", "Tahan ↑  ·  ke pengalih TV / Radio");
        a("Hold OK  ·  add / remove favorite", "按住 OK  ·  添加 / 移除收藏", "OK 長押し  ·  お気に入りに追加 / 削除", "OK 길게 누르기  ·  즐겨찾기 추가 / 삭제", "OK दबाए रखें  ·  पसंदीदा जोड़ें / हटाएं", "Giữ OK  ·  thêm / bỏ yêu thích", "กด OK ค้าง  ·  เพิ่ม / ลบรายการโปรด", "Tahan OK  ·  tambah / hapus favorit");
        a("→  ·  full screen", "→  ·  全屏", "→  ·  全画面", "→  ·  전체 화면", "→  ·  फ़ुल स्क्रीन", "→  ·  toàn màn hình", "→  ·  เต็มจอ", "→  ·  layar penuh");
        a("←  menu", "←  菜单", "←  メニュー", "←  메뉴", "←  मेनू", "←  menu", "←  เมนู", "←  menu");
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
        a("Time, busiest month, favorites and more", "时长、最活跃的月份、最爱等", "視聴時間、最も多かった月、お気に入りなど", "시간, 가장 활발한 달, 즐겨 본 채널 등", "समय, सबसे व्यस्त महीना, पसंदीदा और बहुत कुछ", "Thời gian, tháng sôi nổi nhất, yêu thích và hơn nữa", "เวลา เดือนที่ดูมากที่สุด รายการโปรด และอื่น ๆ", "Waktu, bulan tersibuk, favorit, dan lainnya");
        a("Time tuned in", "收看收听时长", "視聴時間", "시청·청취 시간", "देखने-सुनने का समय", "Thời gian xem và nghe", "เวลาที่ดูและฟัง", "Waktu menonton dan mendengar");
        a("Days you tuned in", "收看收听天数", "視聴した日数", "시청·청취한 날", "जिन दिनों आपने देखा-सुना", "Số ngày bạn xem và nghe", "จำนวนวันที่ดูและฟัง", "Hari Anda menonton atau mendengar");
        a("Month by month", "按月统计", "月ごと", "월별", "महीने-दर-महीने", "Theo từng tháng", "รายเดือน", "Per bulan");
        a("Busiest month", "最活跃的月份", "最も多かった月", "가장 활발한 달", "सबसे व्यस्त महीना", "Tháng sôi nổi nhất", "เดือนที่ดูมากที่สุด", "Bulan tersibuk");
        a("Busiest day", "最活跃的一天", "最も多かった日", "가장 활발한 날", "सबसे व्यस्त दिन", "Ngày sôi nổi nhất", "วันที่ดูมากที่สุด", "Hari tersibuk");
        a("Streams that failed most", "最常失败的频道", "失敗の多かった配信", "가장 자주 실패한 스트림", "सबसे ज़्यादा विफल स्ट्रीम", "Luồng lỗi nhiều nhất", "สตรีมที่ล้มเหลวบ่อยที่สุด", "Siaran yang paling sering gagal");
        a("Failed %d of %d tries", "%2$d 次中失败 %1$d 次", "%2$d 回中 %1$d 回失敗", "%2$d번 중 %1$d번 실패", "%2$d में से %1$d बार विफल", "Lỗi %d trên %d lần thử", "ล้มเหลว %d จาก %d ครั้ง", "Gagal %d dari %d percobaan");
        a("OK on a channel or station plays it", "在频道或电台上按 OK 即可播放", "チャンネルや局で OK を押すと再生", "채널이나 방송국에서 OK를 누르면 재생", "किसी चैनल या स्टेशन पर OK दबाकर चलाएँ", "Nhấn OK trên kênh hoặc đài để phát", "กด OK ที่ช่องหรือสถานีเพื่อเล่น", "OK pada saluran atau stasiun untuk memutarnya");
        a("BACK to return to Stats", "返回 回到统计", "戻る で統計に戻る", "뒤로 눌러 통계로 돌아가기", "BACK से आंकड़ों पर लौटें", "QUAY LẠI để về Thống kê", "BACK เพื่อกลับไปที่สถิติ", "KEMBALI ke Statistik");
        a("Countries you've tuned in to", "你收看收听过的国家", "視聴した国", "시청·청취한 국가", "जिन देशों को आपने देखा-सुना", "Các quốc gia bạn đã xem hoặc nghe", "ประเทศที่คุณเคยดูหรือฟัง", "Negara yang pernah Anda tonton atau dengar");
        a("Hide streams that failed", "隐藏播放失败的频道", "再生に失敗した配信を隠す", "실패한 스트림 숨기기", "विफल स्ट्रीम छिपाएँ", "Ẩn các luồng bị lỗi", "ซ่อนสตรีมที่เล่นไม่ได้", "Sembunyikan siaran yang gagal");
        a("Channels and stations that didn't play the last time; they're tried again after a week", "上次无法播放的频道和电台；一周后会再次尝试", "前回再生できなかったチャンネルと局。1 週間後に再び試します", "지난번 재생되지 않은 채널과 방송국. 일주일 후 다시 시도합니다", "पिछली बार न चलने वाले चैनल और स्टेशन; एक हफ़्ते बाद फिर आज़माए जाते हैं", "Kênh và đài không phát được lần trước; sẽ được thử lại sau một tuần", "ช่องและสถานีที่เล่นไม่ได้ครั้งล่าสุด จะลองใหม่หลังจากหนึ่งสัปดาห์", "Saluran dan stasiun yang gagal diputar terakhir kali; dicoba lagi setelah seminggu");
        a("That channel isn't working. Trying another…", "该频道无法播放，正在换一个…", "このチャンネルは再生できません。別のチャンネルを試しています…", "이 채널은 재생되지 않습니다. 다른 채널을 시도하는 중…", "यह चैनल नहीं चल रहा। दूसरा आज़मा रहे हैं…", "Kênh này không phát được. Đang thử kênh khác…", "ช่องนี้เล่นไม่ได้ กำลังลองช่องอื่น…", "Saluran ini tidak berfungsi. Mencoba yang lain…");
        a("That station isn't working. Trying another…", "该电台无法播放，正在换一个…", "この局は再生できません。別の局を試しています…", "이 방송국은 재생되지 않습니다. 다른 방송국을 시도하는 중…", "यह स्टेशन नहीं चल रहा। दूसरा आज़मा रहे हैं…", "Đài này không phát được. Đang thử đài khác…", "สถานีนี้เล่นไม่ได้ กำลังลองสถานีอื่น…", "Stasiun ini tidak berfungsi. Mencoba yang lain…");
        a("Random picks from", "随机选择范围", "ランダムの選択範囲", "무작위 선택 범위", "रैंडम चुनाव कहाँ से", "Chọn ngẫu nhiên từ", "สุ่มเลือกจาก", "Pilihan acak dari");
        a("Where Random channel and Random station choose from", "随机频道和随机电台从哪里挑选", "ランダムなチャンネルと局をどこから選ぶか", "무작위 채널과 방송국을 고르는 범위", "रैंडम चैनल और स्टेशन कहाँ से चुने जाएँ", "Kênh và đài ngẫu nhiên được chọn từ đâu", "ช่องและสถานีแบบสุ่มเลือกจากที่ใด", "Dari mana saluran dan stasiun acak dipilih");
        a("All countries", "所有国家", "すべての国", "모든 국가", "सभी देश", "Tất cả quốc gia", "ทุกประเทศ", "Semua negara");
        a("The country you're on", "你当前所在的国家", "今見ている国", "지금 보고 있는 국가", "जिस देश पर आप हैं", "Quốc gia bạn đang xem", "ประเทศที่คุณกำลังดู", "Negara yang sedang Anda buka");
        a("Any", "任意", "すべて", "전체", "कोई भी", "Bất kỳ", "ทั้งหมด", "Semua");
        a("Random TV category", "随机电视频道分类", "ランダム TV カテゴリ", "무작위 TV 카테고리", "रैंडम टीवी श्रेणी", "Danh mục TV ngẫu nhiên", "หมวดหมู่ทีวีแบบสุ่ม", "Kategori TV acak");
        a("Category for Random channel", "随机频道所使用的分类", "ランダムなチャンネルのカテゴリ", "무작위 채널에 사용할 카테고리", "रैंडम चैनल के लिए श्रेणी", "Danh mục cho Kênh ngẫu nhiên", "หมวดหมู่สำหรับช่องสุ่ม", "Kategori untuk Saluran acak");
        a("Random radio genre", "随机电台类型", "ランダムラジオジャンル", "무작위 라디오 장르", "रैंडम रेडियो शैली", "Thể loại radio ngẫu nhiên", "แนววิทยุแบบสุ่ม", "Genre radio acak");
        a("Genre for Random station", "随机电台所使用的类型", "ランダムな局のジャンル", "무작위 방송국에 사용할 장르", "रैंडम स्टेशन के लिए शैली", "Thể loại cho Đài ngẫu nhiên", "แนวเพลงสำหรับสถานีสุ่ม", "Genre untuk Stasiun acak");
        a("← →  jump by letter", "← →  按字母跳转", "← →  頭文字で移動", "← →  첫 글자로 이동", "← →  अक्षर से जाएँ", "← →  nhảy theo chữ cái", "← →  ข้ามตามตัวอักษร", "← →  lompat per huruf");
        a("OK  select  ·  BACK  cancel", "OK  选择  ·  返回  取消", "OK  選択  ·  戻る  キャンセル", "OK  선택  ·  뒤로  취소", "OK  चुनें  ·  BACK  रद्द करें", "OK  chọn  ·  QUAY LẠI  hủy", "OK  เลือก  ·  BACK  ยกเลิก", "OK  pilih  ·  KEMBALI  batal");
        a("No %s channels in %s", "%2$s没有%1$s频道", "%2$s には %1$s のチャンネルがありません", "%2$s에 %1$s 채널이 없습니다", "%2$s में कोई %1$s चैनल नहीं है", "Không có kênh %1$s ở %2$s", "ไม่มีช่อง%1$sใน%2$s", "Tidak ada saluran %1$s di %2$s");
        a("No channels in %s", "%s没有频道", "%s にはチャンネルがありません", "%s에 채널이 없습니다", "%s में कोई चैनल नहीं है", "Không có kênh ở %s", "ไม่มีช่องใน%s", "Tidak ada saluran di %s");
        a("No %s channels found", "未找到%s频道", "%s のチャンネルが見つかりません", "%s 채널을 찾을 수 없습니다", "कोई %s चैनल नहीं मिला", "Không tìm thấy kênh %s", "ไม่พบช่อง%s", "Tidak ada saluran %s yang ditemukan");
        a("No %s stations in %s", "%2$s没有%1$s电台", "%2$s には %1$s の局がありません", "%2$s에 %1$s 방송국이 없습니다", "%2$s में कोई %1$s स्टेशन नहीं है", "Không có đài %1$s ở %2$s", "ไม่มีสถานี%1$sใน%2$s", "Tidak ada stasiun %1$s di %2$s");
        a("No stations in %s", "%s没有电台", "%s には局がありません", "%s에 방송국이 없습니다", "%s में कोई स्टेशन नहीं है", "Không có đài ở %s", "ไม่มีสถานีใน%s", "Tidak ada stasiun di %s");
        a("No %s stations found", "未找到%s电台", "%s の局が見つかりません", "%s 방송국을 찾을 수 없습니다", "कोई %s स्टेशन नहीं मिला", "Không tìm thấy đài %s", "ไม่พบสถานี%s", "Tidak ada stasiun %s yang ditemukan");
        a("Broadcast language", "广播语言", "放送言語", "방송 언어", "प्रसारण भाषा", "Ngôn ngữ phát sóng", "ภาษาที่ออกอากาศ", "Bahasa siaran");
        a("Only show and pick TV channels or radio stations in this language", "仅显示和随机挑选该语言的频道或电台", "この言語のチャンネルや局だけを表示・選択", "이 언어의 채널과 방송국만 표시하고 선택", "केवल इस भाषा के चैनल या स्टेशन दिखाएँ और चुनें", "Chỉ hiển thị và chọn kênh hoặc đài bằng ngôn ngữ này", "แสดงและสุ่มเฉพาะช่องหรือสถานีในภาษานี้", "Hanya tampilkan dan pilih saluran atau stasiun dalam bahasa ini");
        a("Skip broken channels while surfing", "换台时自动跳过无法播放的频道", "切替時に再生できないチャンネルをスキップ", "채널 탐색 시 재생 안 되는 채널 건너뛰기", "बदलते समय न चलने वाले चैनल छोड़ें", "Tự động bỏ qua kênh lỗi khi chuyển kênh", "ข้ามช่องที่เล่นไม่ได้อัตโนมัติขณะเปลี่ยนช่อง", "Lewati saluran rusak saat mengganti saluran");
        a("When changing channels with ↑ / ↓, automatically try the next one if a stream fails", "用 ↑ / ↓ 换台时，若频道无法播放则自动跳到下一个", "↑ / ↓ で切り替えた際、再生できなければ次を試します", "↑ / ↓로 채널을 바꿀 때 재생에 실패하면 다음 채널로 이동", "↑ / ↓ से चैनल बदलते समय विफल होने पर अगला आज़माएँ", "Khi đổi kênh bằng ↑ / ↓, tự động thử kênh tiếp theo nếu lỗi", "เมื่อเปลี่ยนช่องด้วย ↑ / ↓ ให้ลองช่องถัดไปอัตโนมัติหากเล่นไม่ได้", "Saat mengganti saluran dengan ↑ / ↓, otomatis coba berikutnya jika gagal");
        a("That channel isn't working. Skipping to next…", "该频道无法播放，正在跳到下一个…", "このチャンネルは再生できません。次へ進みます…", "이 채널은 재생되지 않습니다. 다음으로 건너뛰는 중…", "यह चैनल नहीं चल रहा। अगले पर जा रहे हैं…", "Kênh này không phát được. Đang chuyển kênh tiếp…", "ช่องนี้เล่นไม่ได้ กำลังข้ามไปช่องถัดไป…", "Saluran ini tidak berfungsi. Melompat ke berikutnya…");
        a("That station isn't working. Skipping to next…", "该电台无法播放，正在跳到下一个…", "この局は再生できません。次へ進みます…", "이 방송국은 재생되지 않습니다. 다음으로 건너뛰는 중…", "यह स्टेशन नहीं चल रहा। अगले पर जा रहे हैं…", "Đài này không phát được. Đang chuyển đài tiếp…", "สถานีนี้เล่นไม่ได้ กำลังข้ามไปสถานีถัดไป…", "Stasiun ini tidak berfungsi. Melompat ke berikutnya…");
        a("Sleep timer", "睡眠定时", "スリープタイマー", "취침 타이머", "स्लीप टाइमर", "Hẹn giờ tắt", "ตั้งเวลาปิด", "Pengatur waktu tidur");
        a("Automatically stop playback after a set time", "到时间后自动停止播放", "指定時間後に自動で再生を停止します", "설정한 시간 후 자동으로 재생을 중지합니다", "तय समय के बाद प्लेबैक अपने आप बंद करें", "Tự động dừng phát sau khoảng thời gian đã chọn", "หยุดเล่นอัตโนมัติเมื่อครบเวลาที่กำหนด", "Hentikan pemutaran secara otomatis setelah waktu tertentu");
        a("%d min left", "剩余 %d 分钟", "残り %d 分", "%d분 남음", "%d मिनट बाकी", "Còn %d phút", "เหลืออีก %d นาที", "Tersisa %d mnt");
        a("Sleep timer off", "睡眠定时已关闭", "スリープタイマー オフ", "취침 타이머 꺼짐", "स्लीप टाइमर बंद", "Đã tắt hẹn giờ", "ปิดตัวตั้งเวลาแล้ว", "Pengatur waktu mati");
        a("Sleep timer: %d min", "睡眠定时：%d 分钟", "スリープタイマー: %d 分", "취침 타이머: %d분", "स्लीप टाइमर: %d मिनट", "Hẹn giờ tắt: %d phút", "ตั้งเวลาปิด: %d นาที", "Pengatur waktu: %d mnt");
        a("Sleep timer: stopping in 1 minute", "睡眠定时：1 分钟后停止", "スリープタイマー: あと 1 分で停止", "취침 타이머: 1분 후 중지", "स्लीप टाइमर: 1 मिनट में बंद होगा", "Hẹn giờ: sẽ dừng sau 1 phút", "ตั้งเวลาปิด: จะหยุดในอีก 1 นาที", "Pengatur waktu: berhenti dalam 1 menit");
        a("Sleep timer ended  ·  press ▶ to resume", "定时已结束  ·  按 ▶ 继续播放", "タイマーが終了しました  ·  ▶ で再開", "취침 타이머 종료  ·  ▶ 눌러 재개", "स्लीप टाइमर पूरा हुआ  ·  चलाने के लिए ▶ दबाएँ", "Đã hết giờ hẹn  ·  nhấn ▶ để phát lại", "หมดเวลาแล้ว  ·  กด ▶ เพื่อเล่นต่อ", "Waktu habis  ·  tekan ▶ untuk melanjutkan");
        a("→  options", "→  选项", "→  オプション", "→  옵션", "→  विकल्प", "→  tùy chọn", "→  ตัวเลือก", "→  opsi");
        a("Options", "选项", "オプション", "옵션", "विकल्प", "Tùy chọn", "ตัวเลือก", "Opsi");
        a("OK  choose  ·  ← or BACK  close", "OK  选择  ·  ← 或返回  关闭", "OK  選択  ·  ← または戻る  閉じる", "OK  선택  ·  ← 또는 뒤로  닫기", "OK  चुनें  ·  ← या BACK  बंद करें", "OK  chọn  ·  ← hoặc QUAY LẠI  đóng", "OK  เลือก  ·  ← หรือ BACK  ปิด", "OK  pilih  ·  ← atau KEMBALI  tutup");
        a("Previous channel", "上一个频道", "前のチャンネル", "이전 채널", "पिछला चैनल", "Kênh trước", "ช่องก่อนหน้า", "Saluran sebelumnya");
        a("No previous channel yet", "还没有上一个频道", "前のチャンネルはまだありません", "이전 채널이 아직 없습니다", "अभी कोई पिछला चैनल नहीं है", "Chưa có kênh trước đó", "ยังไม่มีช่องก่อนหน้า", "Belum ada saluran sebelumnya");
        a("Stream source", "播放源", "ストリームソース", "스트림 소스", "स्ट्रीम स्रोत", "Nguồn phát", "แหล่งสตรีม", "Sumber siaran");
        a("Audio track", "音轨", "音声トラック", "오디오 트랙", "ऑडियो ट्रैक", "Rãnh âm thanh", "แทร็กเสียง", "Trek audio");
        a("Track %d", "音轨 %d", "トラック %d", "트랙 %d", "ट्रैक %d", "Rãnh %d", "แทร็ก %d", "Trek %d");
        a("Split screen", "分屏观看", "画面分割", "화면 분할", "स्प्लिट स्क्रीन", "Chia đôi màn hình", "แบ่งหน้าจอ", "Layar terpisah");
        a("Watch 2 channels side by side", "并排观看 2 个频道", "2 つのチャンネルを並べて視聴", "2개 채널을 나란히 시청", "2 चैनल एक साथ देखें", "Xem 2 kênh song song", "รับชม 2 ช่องพร้อมกัน", "Tonton 2 saluran berdampingan");
        a("Watch up to 4 channels at once", "最多同时观看 4 个频道", "最大 4 つのチャンネルを同時に視聴", "최대 4개 채널을 동시에 시청", "एक साथ अधिकतम 4 चैनल देखें", "Xem tối đa 4 kênh cùng lúc", "รับชมพร้อมกันได้สูงสุด 4 ช่อง", "Tonton hingga 4 saluran sekaligus");
        a("◀ ▲ ▼ ▶  pick stream", "◀ ▲ ▼ ▶  切换画面", "◀ ▲ ▼ ▶  画面を選択", "◀ ▲ ▼ ▶  화면 이동", "◀ ▲ ▼ ▶  स्ट्रीम चुनें", "◀ ▲ ▼ ▶  chọn khung", "◀ ▲ ▼ ▶  เลือกหน้าจอ", "◀ ▲ ▼ ▶  pilih layar");
        a("Quad view", "四分屏", "4 画面表示", "4분할 화면", "4-स्क्रीन व्यू", "Xem 4 màn hình", "มุมมอง 4 ช่อง", "Tampilan 4 layar");
        a("Watch 4 channels at once", "同时观看 4 个频道", "4 つのチャンネルを同時に視聴", "4개 채널을 동시에 시청", "4 चैनल एक साथ देखें", "Xem 4 kênh cùng lúc", "รับชม 4 ช่องพร้อมกัน", "Tonton 4 saluran sekaligus");
        a("Layout", "布局", "レイアウト", "레이아웃", "लेआउट", "Bố cục", "เค้าโครง", "Tata letak");
        a("Grid", "网格", "グリッド", "격자", "ग्रिड", "Lưới", "ตาราง", "Kisi");
        a("Focus", "聚焦", "フォーカス", "집중", "फ़ोकस", "Tiêu điểm", "โฟกัส", "Fokus");
        a("Put in main view", "设为主画面", "メインに表示", "주 화면으로 표시", "मुख्य स्क्रीन पर दिखाएँ", "Đưa lên màn hình chính", "แสดงเป็นจอหลัก", "Jadikan layar utama");
        a("Add stream", "添加频道", "ストリームを追加", "스트림 추가", "स्ट्रीम जोड़ें", "Thêm kênh", "เพิ่มช่อง", "Tambah siaran");
        a("%d of %d streams", "%d / %d 个频道", "%d / %d 画面", "%d / %d개 스트림", "%d में से %d स्ट्रीम", "%d / %d kênh", "%d จาก %d ช่อง", "%d dari %d siaran");
        a("Remove this stream", "移除此频道", "この画面を閉じる", "이 스트림 닫기", "यह स्ट्रीम हटाएँ", "Đóng kênh này", "ปิดช่องนี้", "Hapus siaran ini");
        a("%d streams", "%d 个频道", "%d 画面", "%d개 스트림", "%d स्ट्रीम", "%d kênh", "%d ช่อง", "%d siaran");
        a("Exit multi-view", "退出多画面", "マルチビューを終了", "멀티뷰 종료", "मल्टी-व्यू बंद करें", "Thoát nhiều màn hình", "ออกจากหลายหน้าจอ", "Keluar multi-tampilan");
        a("No more channels available", "没有更多可用频道", "これ以上チャンネルがありません", "더 이상 채널이 없습니다", "और कोई चैनल उपलब्ध नहीं है", "Không còn kênh nào khác", "ไม่มีช่องเพิ่มเติม", "Tidak ada saluran lagi");
        a("Open another channel first to use split screen", "请先打开另一个频道再使用分屏", "画面分割を使うには別のチャンネルを開いてください", "화면 분할을 사용하려면 먼저 다른 채널을 여세요", "स्प्लिट स्क्रीन के लिए पहले दूसरा चैनल खोलें", "Hãy mở thêm một kênh khác trước khi chia màn hình", "เปิดช่องอื่นก่อนเพื่อใช้การแบ่งหน้าจอ", "Buka saluran lain dulu untuk layar terpisah");
        a("← →  switch sound", "← →  切换声音", "← →  音声切替", "← →  소리 전환", "← →  आवाज़ बदलें", "← →  đổi âm thanh", "← →  สลับเสียง", "← →  ganti suara");
        a("Hold OK  streams", "按住 OK  调整画面", "OK 長押し  画面数", "OK 길게  화면 조절", "OK दबाएँ  स्ट्रीम", "Giữ OK  số màn hình", "กด OK ค้าง  จัดการช่อง", "Tahan OK  atur siaran");
        a("Change stream", "更换频道", "チャンネルを変更", "스트림 변경", "चैनल बदलें", "Đổi kênh", "เปลี่ยนช่อง", "Ganti siaran");
        a("Pick a random channel for this pane", "为此画面随机挑选一个频道", "この画面にランダムなチャンネルを選ぶ", "이 화면에 무작위 채널 선택", "इस हिस्से के लिए रैंडम चैनल चुनें", "Chọn một kênh ngẫu nhiên cho khung này", "สุ่มช่องสำหรับหน้าจอนี้", "Pilih saluran acak untuk panel ini");
        a("OK  change stream", "OK  更换频道", "OK  チャンネル変更", "OK  스트림 변경", "OK  चैनल बदलें", "OK  đổi kênh", "OK  เปลี่ยนช่อง", "OK  ganti siaran");
        a("Hold OK  options", "按住 OK  选项", "OK 長押し  オプション", "OK 길게  옵션", "OK दबाएँ  विकल्प", "Giữ OK  tùy chọn", "กด OK ค้าง  ตัวเลือก", "Tahan OK  opsi");
        a("← →  switch tab  ·  OK  select  ·  BACK  close", "← →  切换标签  ·  OK  选择  ·  返回  关闭", "← →  タブ切替  ·  OK  選択  ·  戻る  閉じる", "← →  탭 전환  ·  OK  선택  ·  뒤로  닫기", "← →  टैब बदलें  ·  OK  चुनें  ·  BACK  बंद करें", "← →  đổi tab  ·  OK  chọn  ·  QUAY LẠI  đóng", "← →  สลับแท็บ  ·  OK  เลือก  ·  BACK  ปิด", "← →  ganti tab  ·  OK  pilih  ·  KEMBALI  tutup");
        a("List", "列表", "リスト", "목록", "सूची", "Danh sách", "รายการ", "Daftar");
        a("Countries", "国家", "国", "국가", "देश", "Quốc gia", "ประเทศ", "Negara");
        a("Random", "随机", "ランダム", "무작위", "रैंडम", "Ngẫu nhiên", "สุ่ม", "Acak");
        a("Search channels…", "搜索频道…", "チャンネルを検索…", "채널 검색…", "चैनल खोजें…", "Tìm kênh…", "ค้นหาช่อง…", "Cari saluran…");
        a("BACK  exit multi-view", "返回  退出多画面", "戻る  終了", "뒤로  종료", "BACK  बंद करें", "QUAY LẠI  thoát", "BACK  ออก", "KEMBALI  keluar");
        a("Add to favorites", "添加到收藏", "お気に入りに追加", "즐겨찾기에 추가", "पसंदीदा में जोड़ें", "Thêm vào yêu thích", "เพิ่มในรายการโปรด", "Tambah ke favorit");
        a("Remove favorite", "取消收藏", "お気に入りから削除", "즐겨찾기에서 삭제", "पसंदीदा से हटाएँ", "Bỏ khỏi yêu thích", "ลบออกจากรายการโปรด", "Hapus favorit");
        a("Backup & restore", "备份与恢复", "バックアップと復元", "백업 및 복원", "बैकअप और रीस्टोर", "Sao lưu & khôi phục", "สำรองและกู้คืน", "Cadangkan & pulihkan");
        a("Back up, restore or sync with another TV over Wi-Fi", "通过 Wi-Fi 备份、恢复或与其他电视同步", "Wi-Fi 経由でバックアップ・復元・他のテレビと同期", "Wi-Fi로 백업, 복원 또는 다른 TV와 동기화", "Wi-Fi से बैकअप, रीस्टोर या दूसरे टीवी से सिंक करें", "Sao lưu, khôi phục hoặc đồng bộ với TV khác qua Wi-Fi", "สำรอง กู้คืน หรือซิงค์กับทีวีเครื่องอื่นผ่าน Wi-Fi", "Cadangkan, pulihkan, atau sinkronkan dengan TV lain via Wi-Fi");
        a("From a phone or computer on the same Wi-Fi", "从同一 Wi-Fi 下的手机或电脑", "同じ Wi-Fi のスマホやパソコンから", "같은 Wi-Fi의 휴대폰 또는 컴퓨터에서", "उसी Wi-Fi पर फ़ोन या कंप्यूटर से", "Từ điện thoại hoặc máy tính cùng Wi-Fi", "จากโทรศัพท์หรือคอมพิวเตอร์บน Wi-Fi เดียวกัน", "Dari ponsel atau komputer di Wi-Fi yang sama");
        a("Open this address in a web browser to download or upload a backup file:", "在浏览器中打开此地址即可下载或上传备份文件：", "ブラウザでこのアドレスを開いてバックアップを保存・復元：", "브라우저에서 이 주소를 열어 백업 파일을 다운로드하거나 업로드하세요:", "बैकअप फ़ाइल डाउनलोड या अपलोड करने के लिए यह पता ब्राउज़र में खोलें:", "Mở địa chỉ này trên trình duyệt để tải xuống hoặc tải lên tệp sao lưu:", "เปิดที่อยู่นี้ในเบราว์เซอร์เพื่อดาวน์โหลดหรืออัปโหลดไฟล์สำรอง:", "Buka alamat ini di browser untuk mengunduh atau mengunggah file cadangan:");
        a("Sync from another TV", "从另一台电视同步", "他のテレビから同期", "다른 TV에서 동기화", "दूसरे टीवी से सिंक करें", "Đồng bộ từ TV khác", "ซิงค์จากทีวีเครื่องอื่น", "Sinkronkan dari TV lain");
        a("Open Backup & restore on the other TV, then type its IP address here:", "在另一台电视上打开“备份与恢复”，然后在此输入它的 IP 地址：", "もう一台のテレビでバックアップと復元を開き、IP アドレスを入力：", "다른 TV에서 백업 및 복원을 연 다음 여기에 IP 주소를 입력하세요:", "दूसरे टीवी पर बैकअप और रीस्टोर खोलें, फिर उसका IP पता यहाँ लिखें:", "Mở Sao lưu & khôi phục trên TV kia, rồi nhập địa chỉ IP vào đây:", "เปิดสำรองและกู้คืนบนทีวีอีกเครื่อง แล้วพิมพ์ IP ที่นี่:", "Buka Cadangkan & pulihkan di TV lain, lalu ketik alamat IP-nya di sini:");
        a("Restore from TV", "从电视恢复", "テレビから復元", "TV에서 복원", "टीवी से रीस्टोर करें", "Khôi phục từ TV", "กู้คืนจากทีวี", "Pulihkan dari TV");
        a("Close", "关闭", "閉じる", "닫기", "बंद करें", "Đóng", "ปิด", "Tutup");
        a("Not connected to Wi-Fi", "未连接 Wi-Fi", "Wi-Fi に未接続", "Wi-Fi에 연결되지 않음", "Wi-Fi से जुड़ा नहीं है", "Chưa kết nối Wi-Fi", "ไม่ได้เชื่อมต่อ Wi-Fi", "Tidak terhubung ke Wi-Fi");
        a("Couldn't start local backup server", "无法启动本地备份服务", "ローカルサーバーを起動できませんでした", "로컬 백업 서버를 시작할 수 없습니다", "लोकल बैकअप सर्वर शुरू नहीं हो सका", "Không thể khởi động máy chủ sao lưu", "ไม่สามารถเริ่มเซิร์ฟเวอร์สำรองได้", "Gagal memulai server cadangan lokal");
        a("Enter the other TV's IP address first", "请先输入另一台电视的 IP 地址", "先に他のテレビの IP アドレスを入力してください", "먼저 다른 TV의 IP 주소를 입력하세요", "पहले दूसरे टीवी का IP पता दर्ज करें", "Hãy nhập địa chỉ IP của TV kia trước", "กรอก IP ของทีวีอีกเครื่องก่อน", "Masukkan alamat IP TV lain terlebih dahulu");
        a("Connecting…", "正在连接…", "接続中…", "연결 중…", "कनेक्ट हो रहा है…", "Đang kết nối…", "กำลังเชื่อมต่อ…", "Menghubungkan…");
        a("Backup restored", "备份已恢复", "バックアップを復元しました", "백업이 복원되었습니다", "बैकअप रीस्टोर हो गया", "Đã khôi phục sao lưu", "กู้คืนข้อมูลสำรองแล้ว", "Cadangan dipulihkan");
        a("Couldn't restore from that address", "无法从该地址恢复", "そのアドレスから復元できませんでした", "해당 주소에서 복원할 수 없습니다", "उस पते से रीस्टोर नहीं हो सका", "Không thể khôi phục từ địa chỉ đó", "ไม่สามารถกู้คืนจากที่อยู่นั้นได้", "Gagal memulihkan dari alamat tersebut");
        a("Category", "类别", "カテゴリ", "카테고리", "श्रेणी", "Thể loại", "หมวดหมู่", "Kategori");
        a("All categories", "所有类别", "すべてのカテゴリ", "모든 카테고리", "सभी श्रेणियाँ", "Tất cả thể loại", "ทุกหมวดหมู่", "Semua kategori");
        a("Clear filters", "清除筛选", "フィルターを解除", "필터 지우기", "फ़िल्टर हटाएँ", "Xóa bộ lọc", "ล้างตัวกรอง", "Hapus filter");
        a("By country", "按国家", "国別", "국가별", "देश के अनुसार", "Theo quốc gia", "ตามประเทศ", "Per negara");
        a("Search, favorites, recent, or by country", "搜索、收藏、最近或按国家", "検索、お気に入り、最近、国別", "검색, 즐겨찾기, 최근 또는 국가별", "खोजें, पसंदीदा, हाल के या देश के अनुसार", "Tìm kiếm, yêu thích, gần đây hoặc theo quốc gia", "ค้นหา รายการโปรด ล่าสุด หรือตามประเทศ", "Cari, favorit, terbaru, atau per negara");
        a("↑ ↓  scroll", "↑ ↓  滚动", "↑ ↓  スクロール", "↑ ↓  스크롤", "↑ ↓  स्क्रॉल करें", "↑ ↓  cuộn", "↑ ↓  เลื่อน", "↑ ↓  gulir");
        a("↑ ↓ in full screen  ·  change channel", "全屏时 ↑ ↓  ·  换台", "全画面で ↑ ↓  ·  チャンネル切替", "전체 화면에서 ↑ ↓  ·  채널 변경", "फ़ुल स्क्रीन में ↑ ↓  ·  चैनल बदलें", "↑ ↓ khi toàn màn hình  ·  đổi kênh", "↑ ↓ ขณะเต็มจอ  ·  เปลี่ยนช่อง", "↑ ↓ di layar penuh  ·  ganti saluran");
        a("Country", "国家/地区", "国", "국가", "देश", "Quốc gia", "ประเทศ", "Negara");
        a("OK to open", "按 OK 打开", "OK で開く", "OK로 열기", "खोलने के लिए OK", "OK để mở", "กด OK เพื่อเปิด", "OK untuk membuka");
        a("1 channel", "1 个频道", "1 チャンネル", "채널 1개", "1 चैनल", "1 kênh", "1 ช่อง", "1 saluran");
        a("%d channels", "%d 个频道", "%d チャンネル", "채널 %d개", "%d चैनल", "%d kênh", "%d ช่อง", "%d saluran");
        a("1 station", "1 个电台", "1 局", "방송국 1개", "1 स्टेशन", "1 đài", "1 สถานี", "1 stasiun");
        a("%d stations", "%d 个电台", "%d 局", "방송국 %d개", "%d स्टेशन", "%d đài", "%d สถานี", "%d stasiun");
        a("1 country", "1 个国家/地区", "1 か国", "1개 국가", "1 देश", "1 quốc gia", "1 ประเทศ", "1 negara");
        a("%d countries", "%d 个国家/地区", "%d か国", "%d개 국가", "%d देश", "%d quốc gia", "%d ประเทศ", "%d negara");
        a("loading more…", "正在加载更多…", "さらに読み込み中…", "더 불러오는 중…", "और लोड हो रहे हैं…", "đang tải thêm…", "กำลังโหลดเพิ่ม…", "memuat lagi…");
        a("All", "全部", "すべて", "전체", "सभी", "Tất cả", "ทั้งหมด", "Semua");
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
        a("No favorites yet.\nHold OK on a channel to add it here.", "还没有收藏。\n在频道上按住 OK 即可添加到这里。", "お気に入りはまだありません。\nチャンネルで OK を長押しすると追加されます。", "아직 즐겨찾기가 없습니다.\n채널에서 OK를 길게 누르면 여기에 추가됩니다.", "अभी कोई पसंदीदा नहीं।\nकिसी चैनल पर OK दबाए रखें, वह यहाँ जुड़ जाएगा।", "Chưa có mục yêu thích.\nGiữ OK trên một kênh để thêm vào đây.", "ยังไม่มีรายการโปรด\nกด OK ค้างที่ช่องเพื่อเพิ่มที่นี่", "Belum ada favorit.\nTahan OK pada saluran untuk menambahkannya di sini.");
        a("No favorites yet.\nHold OK on a station to add it here.", "还没有收藏。\n在电台上按住 OK 即可添加到这里。", "お気に入りはまだありません。\n局で OK を長押しすると追加されます。", "아직 즐겨찾기가 없습니다.\n방송국에서 OK를 길게 누르면 여기에 추가됩니다.", "अभी कोई पसंदीदा नहीं।\nकिसी स्टेशन पर OK दबाए रखें, वह यहाँ जुड़ जाएगा।", "Chưa có mục yêu thích.\nGiữ OK trên một đài để thêm vào đây.", "ยังไม่มีรายการโปรด\nกด OK ค้างที่สถานีเพื่อเพิ่มที่นี่", "Belum ada favorit.\nTahan OK pada stasiun untuk menambahkannya di sini.");
        a("No stations found.", "没有找到电台。", "局が見つかりません。", "방송국을 찾을 수 없습니다.", "कोई स्टेशन नहीं मिला।", "Không tìm thấy đài nào.", "ไม่พบสถานี", "Tidak ada stasiun.");
        a("No channels here.", "这里没有频道。", "チャンネルはありません。", "채널이 없습니다.", "यहाँ कोई चैनल नहीं है।", "Không có kênh nào ở đây.", "ไม่มีช่องที่นี่", "Tidak ada saluran di sini.");
        a("No stations here.", "这里没有电台。", "局はありません。", "방송국이 없습니다.", "यहाँ कोई स्टेशन नहीं है।", "Không có đài nào ở đây.", "ไม่มีสถานีที่นี่", "Tidak ada stasiun di sini.");
        a("Couldn't load this list.\nCheck the internet connection and try again.", "无法加载此列表。\n请检查网络连接后重试。", "この一覧を読み込めませんでした。\nインターネット接続を確認してもう一度お試しください。", "이 목록을 불러올 수 없습니다.\n인터넷 연결을 확인하고 다시 시도하세요.", "यह सूची लोड नहीं हो सकी।\nइंटरनेट कनेक्शन जांचकर फिर से कोशिश करें।", "Không tải được danh sách này.\nKiểm tra kết nối internet rồi thử lại.", "โหลดรายการนี้ไม่ได้\nตรวจสอบการเชื่อมต่ออินเทอร์เน็ตแล้วลองอีกครั้ง", "Daftar ini tidak dapat dimuat.\nPeriksa koneksi internet lalu coba lagi.");
        a("Type a station or country name, then press Search.", "输入电台或国家/地区名称，然后按搜索。", "局名か国名を入力して、検索を押してください。", "방송국 또는 국가 이름을 입력한 다음 검색을 누르세요.", "किसी स्टेशन या देश का नाम लिखें, फिर खोजें दबाएं।", "Nhập tên đài hoặc quốc gia, rồi nhấn Tìm kiếm.", "พิมพ์ชื่อสถานีหรือประเทศ แล้วกดค้นหา", "Ketik nama stasiun atau negara, lalu tekan Cari.");
        a("Type part of a channel or country name.", "输入频道或国家/地区名称的一部分。", "チャンネル名か国名の一部を入力してください。", "채널 또는 국가 이름의 일부를 입력하세요.", "किसी चैनल या देश के नाम का हिस्सा लिखें।", "Nhập một phần tên kênh hoặc quốc gia.", "พิมพ์ชื่อช่องหรือประเทศบางส่วน", "Ketik sebagian nama saluran atau negara.");
        a("No stations match “%s”.", "没有与“%s”匹配的电台。", "「%s」に一致する局はありません。", "'%s'와(과) 일치하는 방송국이 없습니다.", "“%s” से मेल खाता कोई स्टेशन नहीं।", "Không có đài nào khớp với “%s”.", "ไม่มีสถานีที่ตรงกับ “%s”", "Tidak ada stasiun yang cocok dengan “%s”.");
        a("No channels or countries match “%s”.", "没有与“%s”匹配的频道或国家/地区。", "「%s」に一致するチャンネルや国はありません。", "'%s'와(과) 일치하는 채널이나 국가가 없습니다.", "“%s” से मेल खाता कोई चैनल या देश नहीं।", "Không có kênh hay quốc gia nào khớp với “%s”.", "ไม่มีช่องหรือประเทศที่ตรงกับ “%s”", "Tidak ada saluran atau negara yang cocok dengan “%s”.");
        a("Couldn't load the rest of this list", "无法加载列表的其余部分", "一覧の残りを読み込めませんでした", "목록의 나머지를 불러올 수 없습니다", "सूची का बाकी हिस्सा लोड नहीं हो सका", "Không tải được phần còn lại của danh sách", "โหลดรายการที่เหลือไม่ได้", "Sisa daftar tidak dapat dimuat");
        a("Couldn't reach the radio directory", "无法连接电台目录", "ラジオ局の一覧に接続できませんでした", "라디오 디렉터리에 연결할 수 없습니다", "रेडियो डायरेक्टरी से जुड़ नहीं सका", "Không kết nối được danh bạ radio", "เชื่อมต่อไดเรกทอรีวิทยุไม่ได้", "Direktori radio tidak dapat dihubungi");
        a("The channel list is still loading", "频道列表仍在加载", "チャンネル一覧はまだ読み込み中です", "채널 목록을 아직 불러오는 중입니다", "चैनल सूची अभी लोड हो रही है", "Danh sách kênh vẫn đang tải", "รายการช่องยังโหลดอยู่", "Daftar saluran masih dimuat");
        a("The station list is still loading", "电台列表仍在加载", "局の一覧はまだ読み込み中です", "방송국 목록을 아직 불러오는 중입니다", "स्टेशन सूची अभी लोड हो रही है", "Danh sách đài vẫn đang tải", "รายการสถานียังโหลดอยู่", "Daftar stasiun masih dimuat");
        a("Couldn't load the map", "无法加载地图", "地図を読み込めませんでした", "지도를 불러올 수 없습니다", "नक्शा लोड नहीं हो सका", "Không tải được bản đồ", "โหลดแผนที่ไม่ได้", "Peta tidak dapat dimuat");
        a("Added to favorites", "已添加到收藏", "お気に入りに追加しました", "즐겨찾기에 추가했습니다", "पसंदीदा में जोड़ा गया", "Đã thêm vào yêu thích", "เพิ่มในรายการโปรดแล้ว", "Ditambahkan ke favorit");
        a("Removed from favorites", "已从收藏中移除", "お気に入りから削除しました", "즐겨찾기에서 삭제했습니다", "पसंदीदा से हटाया गया", "Đã bỏ khỏi yêu thích", "ลบออกจากรายการโปรดแล้ว", "Dihapus dari favorit");

        // ---- Playback
        a("Trying backup stream %d of %d…", "正在尝试备用源 %d/%d…", "予備のストリーム %d/%d を試しています…", "예비 스트림 %d/%d 시도 중…", "बैकअप स्ट्रीम %d / %d आज़मा रहे हैं…", "Đang thử nguồn dự phòng %d/%d…", "กำลังลองสตรีมสำรอง %d จาก %d…", "Mencoba stream cadangan %d dari %d…");
        a("This channel isn't working right now.\nIt may be offline or blocked in your region.", "此频道暂时无法播放。\n它可能已下线，或在你所在的地区被屏蔽。", "このチャンネルは現在再生できません。\nオフラインか、お住まいの地域でブロックされている可能性があります。", "지금은 이 채널을 재생할 수 없습니다.\n오프라인이거나 지역에서 차단되었을 수 있습니다.", "यह चैनल अभी नहीं चल रहा।\nयह ऑफ़लाइन हो सकता है या आपके क्षेत्र में ब्लॉक हो सकता है।", "Kênh này hiện không hoạt động.\nCó thể kênh đang ngoại tuyến hoặc bị chặn ở khu vực của bạn.", "ช่องนี้ใช้งานไม่ได้ในขณะนี้\nอาจออฟไลน์หรือถูกบล็อกในภูมิภาคของคุณ", "Saluran ini sedang tidak berfungsi.\nMungkin sedang offline atau diblokir di wilayah Anda.");
        a("This station isn't working right now.\nIt may be offline or blocked in your region.", "此电台暂时无法播放。\n它可能已下线，或在你所在的地区被屏蔽。", "この局は現在再生できません。\nオフラインか、お住まいの地域でブロックされている可能性があります。", "지금은 이 방송국을 재생할 수 없습니다.\n오프라인이거나 지역에서 차단되었을 수 있습니다.", "यह स्टेशन अभी नहीं चल रहा।\nयह ऑफ़लाइन हो सकता है या आपके क्षेत्र में ब्लॉक हो सकता है।", "Đài này hiện không hoạt động.\nCó thể đài đang ngoại tuyến hoặc bị chặn ở khu vực của bạn.", "สถานีนี้ใช้งานไม่ได้ในขณะนี้\nอาจออฟไลน์หรือถูกบล็อกในภูมิภาคของคุณ", "Stasiun ini sedang tidak berfungsi.\nMungkin sedang offline atau diblokir di wilayah Anda.");
        a("Press ↑ or ↓ for another one.", "按 ↑ 或 ↓ 换一个。", "↑ か ↓ で別のものに切り替えます。", "↑ 또는 ↓를 눌러 다른 항목으로 바꾸세요.", "दूसरे के लिए ↑ या ↓ दबाएं।", "Nhấn ↑ hoặc ↓ để chọn cái khác.", "กด ↑ หรือ ↓ เพื่อเปลี่ยน", "Tekan ↑ atau ↓ untuk yang lain.");
        a("Paused  ·  press ▶ to resume", "已暂停  ·  按 ▶ 继续", "一時停止中  ·  ▶ で再開", "일시정지됨  ·  ▶를 눌러 계속", "रुका हुआ  ·  फिर से चलाने के लिए ▶ दबाएं", "Đã tạm dừng  ·  nhấn ▶ để tiếp tục", "หยุดชั่วคราว  ·  กด ▶ เพื่อเล่นต่อ", "Dijeda  ·  tekan ▶ untuk melanjutkan");
        a("Stream %d of %d", "源 %d/%d", "ストリーム %d/%d", "스트림 %d/%d", "स्ट्रीम %d / %d", "Nguồn %d/%d", "สตรีม %d จาก %d", "Stream %d dari %d");
        a("↑ ↓  change channel", "↑ ↓  换台", "↑ ↓  チャンネル切替", "↑ ↓  채널 변경", "↑ ↓  चैनल बदलें", "↑ ↓  đổi kênh", "↑ ↓  เปลี่ยนช่อง", "↑ ↓  ganti saluran");
        a("↑ ↓  change station", "↑ ↓  换电台", "↑ ↓  局を切替", "↑ ↓  방송국 변경", "↑ ↓  स्टेशन बदलें", "↑ ↓  đổi đài", "↑ ↓  เปลี่ยนสถานี", "↑ ↓  ganti stasiun");
        a("Hold OK  favorite", "按住 OK  收藏", "OK 長押し  お気に入り", "OK 길게  즐겨찾기", "OK दबाए रखें  पसंदीदा", "Giữ OK  yêu thích", "กด OK ค้าง  รายการโปรด", "Tahan OK  favorit");
        a("BACK  guide", "返回  节目指南", "戻る  番組表", "뒤로  가이드", "BACK  गाइड", "QUAY LẠI  hướng dẫn", "BACK  ผังรายการ", "KEMBALI  panduan");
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
        a("Live delay", "直播延迟", "ライブ遅延", "실시간 지연", "लाइव देरी", "Độ trễ trực tiếp", "ความล่าช้าของไลฟ์", "Jeda siaran");
        a("Paused", "已暂停", "一時停止中", "일시정지됨", "रुका हुआ", "Đã tạm dừng", "หยุดชั่วคราวอยู่", "Dijeda");
        a("Playback details in a corner of each stream", "在每路直播的角落显示播放详情", "各ストリームの隅に再生の詳細を表示", "각 스트림 모서리에 재생 정보 표시", "हर स्ट्रीम के कोने में प्लेबैक विवरण", "Chi tiết phát ở góc mỗi luồng", "รายละเอียดการเล่นที่มุมของแต่ละสตรีม", "Detail pemutaran di sudut setiap siaran");
        a("Playback error", "播放错误", "再生エラー", "재생 오류", "प्लेबैक त्रुटि", "Lỗi phát", "ข้อผิดพลาดในการเล่น", "Kesalahan pemutaran");
        a("Playing", "播放中", "再生中", "재생 중", "चल रहा है", "Đang phát", "กำลังเล่น", "Diputar");
        a("Quality", "画质", "画質", "화질", "गुणवत्ता", "Chất lượng", "คุณภาพ", "Kualitas");
        a("Shown", "已显示", "表示", "표시", "दिख रहा", "Đang hiện", "แสดงอยู่", "Ditampilkan");
        a("Stream health", "播放状态", "配信の状態", "스트림 상태", "स्ट्रीम की स्थिति", "Tình trạng luồng", "สถานะสตรีม", "Kondisi siaran");
        a("Stream health position", "直播状态的位置", "ストリームの状態の位置", "스트림 상태 위치", "स्ट्रीम की स्थिति का स्थान", "Vị trí tình trạng luồng", "ตำแหน่งสถานะสตรีม", "Posisi kondisi siaran");
        a("The corner where they appear", "显示的位置", "表示する隅", "표시되는 모서리", "वह कोना जहाँ ये दिखते हैं", "Góc hiển thị", "มุมที่แสดง", "Sudut tempat ditampilkan");
        a("The stream has ended.", "直播已结束。", "配信は終了しました。", "방송이 종료되었습니다.", "स्ट्रीम समाप्त हो गई है।", "Buổi phát đã kết thúc.", "สตรีมจบแล้ว", "Siaran telah berakhir.");
        a("Time buffering", "缓冲时间", "バッファ時間", "버퍼링 시간", "बफ़र समय", "Thời gian tải đệm", "เวลาบัฟเฟอร์", "Waktu buffering");
        a("Top left", "左上", "左上", "왼쪽 위", "ऊपर बाएँ", "Trên cùng bên trái", "ซ้ายบน", "Kiri atas");
        a("Top right", "右上", "右上", "오른쪽 위", "ऊपर दाएँ", "Trên cùng bên phải", "ขวาบน", "Kanan atas");
        a("Video", "视频", "動画", "동영상", "वीडियो", "Video", "วิดีโอ", "Video");
        a("Watch this one full screen", "全屏观看这个", "これを全画面で見る", "이 방송을 전체 화면으로 보기", "इसे फ़ुल स्क्रीन देखें", "Xem luồng này toàn màn hình", "ดูอันนี้แบบเต็มจอ", "Tonton yang ini layar penuh");

        // ---- Search & browse and Settings sections
        a("Radio only", "仅广播", "ラジオのみ", "라디오만", "केवल रेडियो", "Chỉ radio", "วิทยุเท่านั้น", "Hanya radio");
        a("TV only", "仅电视", "テレビのみ", "TV만", "केवल टीवी", "Chỉ TV", "ทีวีเท่านั้น", "Hanya TV");
        a("Choose a country", "选择国家", "国を選ぶ", "국가 선택", "देश चुनें", "Chọn quốc gia", "เลือกประเทศ", "Pilih negara");
        a("Search & browse", "搜索和浏览", "検索と閲覧", "검색 및 둘러보기", "खोजें और ब्राउज़ करें", "Tìm kiếm & duyệt", "ค้นหาและเลือกดู", "Cari & jelajahi");
        a("Recent searches", "最近搜索", "最近の検索", "최근 검색", "हाल की खोजें", "Tìm kiếm gần đây", "การค้นหาล่าสุด", "Pencarian terbaru");
        a("About & updates", "关于和更新", "情報とアップデート", "정보 및 업데이트", "परिचय और अपडेट", "Giới thiệu & cập nhật", "เกี่ยวกับและอัปเดต", "Tentang & pembaruan");
        a("Backup & data", "备份和数据", "バックアップとデータ", "백업 및 데이터", "बैकअप और डेटा", "Sao lưu & dữ liệu", "สำรองและข้อมูล", "Cadangan & data");
        a("Hold OK  ·  remove", "长按 OK  ·  移除", "OK 長押し  ·  削除", "OK 길게  ·  삭제", "OK दबाए रखें  ·  हटाएँ", "Giữ OK  ·  xóa", "กด OK ค้าง  ·  ลบ", "Tahan OK  ·  hapus");
        a("OK  ·  narrow the results", "OK  ·  缩小结果范围", "OK  ·  結果を絞り込む", "OK  ·  결과 좁히기", "OK  ·  नतीजे सीमित करें", "OK  ·  thu hẹp kết quả", "OK  ·  กรองผลลัพธ์", "OK  ·  persempit hasil");
        a("OK  ·  search again", "OK  ·  再次搜索", "OK  ·  もう一度検索", "OK  ·  다시 검색", "OK  ·  फिर से खोजें", "OK  ·  tìm lại", "OK  ·  ค้นหาอีกครั้ง", "OK  ·  cari lagi");
        a("← →  ·  pick a country", "← →  ·  选择国家", "← →  ·  国を選ぶ", "← →  ·  국가 선택", "← →  ·  देश चुनें", "← →  ·  chọn quốc gia", "← →  ·  เลือกประเทศ", "← →  ·  pilih negara");
        a("OK or ← → to change  ·  BACK to go back", "按 OK 或 ← → 更改  ·  按返回后退", "OK か ← → で変更  ·  戻るで戻る", "OK 또는 ← →로 변경  ·  뒤로로 돌아가기", "बदलने के लिए OK या ← →  ·  वापस जाने के लिए BACK", "OK hoặc ← → để đổi  ·  QUAY LẠI để trở về", "OK หรือ ← → เพื่อเปลี่ยน  ·  ย้อนกลับเพื่อกลับ", "OK atau ← → untuk mengubah  ·  KEMBALI untuk kembali");

        // ---- Globe
        a("Pick a country", "选择国家/地区", "国を選んでください", "국가를 선택하세요", "कोई देश चुनें", "Chọn một quốc gia", "เลือกประเทศ", "Pilih negara");
        a("◀ ▲ ▼ ▶  next country", "◀ ▲ ▼ ▶  下一个国家/地区", "◀ ▲ ▼ ▶  次の国", "◀ ▲ ▼ ▶  다음 국가", "◀ ▲ ▼ ▶  अगला देश", "◀ ▲ ▼ ▶  quốc gia kế tiếp", "◀ ▲ ▼ ▶  ประเทศถัดไป", "◀ ▲ ▼ ▶  negara berikutnya");
        a("OK  open   ·   BACK  close", "OK  打开   ·   返回  关闭", "OK  開く   ·   戻る  閉じる", "OK  열기   ·   뒤로  닫기", "OK  खोलें   ·   BACK  बंद करें", "OK  mở   ·   QUAY LẠI  đóng", "OK  เปิด   ·   BACK  ปิด", "OK  buka   ·   KEMBALI  tutup");

        // ---- Settings
        a("OK or ← → to change  ·  BACK to close", "按 OK 或 ← → 更改  ·  按返回关闭", "OK か ← → で変更  ·  戻るで閉じる", "OK 또는 ← →로 변경  ·  뒤로 버튼으로 닫기", "बदलने के लिए OK या ← →  ·  बंद करने के लिए BACK", "OK hoặc ← → để đổi  ·  QUAY LẠI để đóng", "กด OK หรือ ← → เพื่อเปลี่ยน  ·  กด BACK เพื่อปิด", "OK atau ← → untuk mengubah  ·  KEMBALI untuk menutup");
        a("On", "开", "オン", "켜짐", "चालू", "Bật", "เปิด", "Aktif");
        a("Off", "关", "オフ", "꺼짐", "बंद", "Tắt", "ปิด", "Nonaktif");
        a("Language", "语言", "言語", "언어", "भाषा", "Ngôn ngữ", "ภาษา", "Bahasa");
        a("Menu language", "菜单语言", "メニューの言語", "메뉴 언어", "मेन्यू की भाषा", "Ngôn ngữ menu", "ภาษาของเมนู", "Bahasa menu");
        a("Language for menus and messages", "菜单和提示使用的语言", "メニューとメッセージの言語", "메뉴와 메시지에 사용할 언어", "मेन्यू और संदेशों की भाषा", "Ngôn ngữ cho menu và thông báo", "ภาษาสำหรับเมนูและข้อความ", "Bahasa untuk menu dan pesan");
        a("Device language", "跟随设备", "デバイスの言語", "기기 언어", "डिवाइस की भाषा", "Ngôn ngữ thiết bị", "ภาษาของอุปกรณ์", "Bahasa perangkat");
        a("Start-up", "启动", "起動時", "시작", "शुरुआत", "Khởi động", "เมื่อเปิดแอป", "Saat dibuka");
        a("Start in", "启动时进入", "起動時のモード", "시작 모드", "किसमें शुरू करें", "Mở ở chế độ", "เริ่มที่", "Mulai di");
        a("Which mode WorldTV opens in", "WorldTV 打开时进入哪种模式", "WorldTV を開いたときのモード", "WorldTV를 열 때의 모드", "WorldTV किस मोड में खुले", "WorldTV mở ở chế độ nào", "WorldTV เปิดในโหมดใด", "Mode saat WorldTV dibuka");
        a("Last used", "上次使用", "前回のモード", "마지막 사용", "पिछली बार वाला", "Lần dùng trước", "ที่ใช้ล่าสุด", "Terakhir dipakai");
        a("Resume the last channel", "继续播放上次的频道", "前回のチャンネルを再開", "마지막 채널 이어서 재생", "पिछला चैनल फिर से चलाएं", "Tiếp tục kênh trước", "เล่นช่องล่าสุดต่อ", "Lanjutkan saluran terakhir");
        a("Keep playing what was on when you left", "继续播放你离开时的内容", "終了したときに再生していたものを続けます", "종료할 때 재생 중이던 항목을 계속 재생합니다", "जो आपके जाते समय चल रहा था, वही चलता रहे", "Tiếp tục phát nội dung lúc bạn thoát", "เล่นสิ่งที่เปิดอยู่ตอนที่ออกต่อ", "Lanjutkan yang diputar saat Anda keluar");
        a("Start in full screen", "以全屏启动", "全画面で起動", "전체 화면으로 시작", "फ़ुल स्क्रीन में शुरू करें", "Mở ở toàn màn hình", "เริ่มแบบเต็มจอ", "Mulai di layar penuh");
        a("When resuming, go straight to full screen", "继续播放时直接进入全屏", "再開時にすぐ全画面にします", "이어서 재생할 때 바로 전체 화면으로 전환", "फिर से चलाते समय सीधे फ़ुल स्क्रीन", "Khi tiếp tục, vào thẳng toàn màn hình", "เมื่อเล่นต่อ ให้เข้าเต็มจอทันที", "Saat melanjutkan, langsung ke layar penuh");
        a("Browsing", "浏览", "ブラウズ", "탐색", "ब्राउज़िंग", "Duyệt", "การเรียกดู", "Menjelajah");
        a("Fold the menu while browsing", "浏览时收起菜单", "ブラウズ中はメニューを閉じる", "탐색 중 메뉴 접기", "ब्राउज़ करते समय मेन्यू छिपाएं", "Thu gọn menu khi duyệt", "พับเมนูเมื่อเรียกดู", "Lipat menu saat menjelajah");
        a("Hide the left menu when you move into a list", "进入列表时隐藏左侧菜单", "一覧に移動すると左のメニューを隠します", "목록으로 이동하면 왼쪽 메뉴를 숨깁니다", "सूची में जाने पर बायाँ मेन्यू छिप जाता है", "Ẩn menu bên trái khi vào danh sách", "ซ่อนเมนูด้านซ้ายเมื่อเข้าไปในรายการ", "Sembunyikan menu kiri saat masuk ke daftar");
        a("Hide region-locked TV channels", "隐藏有地区限制的电视频道", "地域制限のあるチャンネルを隠す", "지역 제한 TV 채널 숨기기", "क्षेत्र-प्रतिबंधित टीवी चैनल छिपाएं", "Ẩn kênh TV giới hạn khu vực", "ซ่อนช่องทีวีที่จำกัดภูมิภาค", "Sembunyikan saluran TV yang terkunci wilayah");
        a("Channels marked as working only in some countries", "仅在部分国家/地区可播放的频道", "一部の国でのみ視聴できるチャンネル", "일부 국가에서만 볼 수 있는 채널", "ऐसे चैनल जो कुछ ही देशों में चलते हैं", "Kênh chỉ xem được ở một số quốc gia", "ช่องที่ดูได้เฉพาะบางประเทศ", "Saluran yang hanya berfungsi di beberapa negara");
        a("Playback", "播放", "再生", "재생", "प्लेबैक", "Phát", "การเล่น", "Pemutaran");
        a("Sound in the preview", "预览时播放声音", "プレビューの音声", "미리보기 소리", "प्रीव्यू में आवाज़", "Âm thanh khi xem trước", "เสียงในตัวอย่าง", "Suara di pratinjau");
        a("Turn off to hear sound only in full screen", "关闭后只在全屏时播放声音", "オフにすると全画面のときだけ音が出ます", "끄면 전체 화면에서만 소리가 납니다", "बंद करने पर आवाज़ सिर्फ़ फ़ुल स्क्रीन में आएगी", "Tắt để chỉ nghe âm thanh khi toàn màn hình", "ปิดเพื่อให้มีเสียงเฉพาะตอนเต็มจอ", "Matikan agar suara hanya ada di layar penuh");
        a("Give up on a stream after", "多久后放弃当前源", "ストリームをあきらめるまで", "스트림 대기 시간", "कितनी देर बाद स्ट्रीम छोड़ें", "Bỏ qua nguồn sau", "เลิกรอสตรีมหลังจาก", "Lewati stream setelah");
        a("How long to wait before trying the backup stream", "尝试备用源之前等待多久", "予備のストリームを試すまでの待ち時間", "예비 스트림을 시도하기 전 대기 시간", "बैकअप स्ट्रीम आज़माने से पहले कितना इंतज़ार करें", "Chờ bao lâu trước khi thử nguồn dự phòng", "รอนานเท่าใดก่อนลองสตรีมสำรอง", "Berapa lama menunggu sebelum mencoba stream cadangan");
        a("%d seconds", "%d 秒", "%d 秒", "%d초", "%d सेकंड", "%d giây", "%d วินาที", "%d detik");
        a("Channel info in full screen", "全屏时的频道信息", "全画面でのチャンネル情報", "전체 화면 채널 정보", "फ़ुल स्क्रीन में चैनल जानकारी", "Thông tin kênh khi toàn màn hình", "ข้อมูลช่องขณะเต็มจอ", "Info saluran di layar penuh");
        a("How long the name stays up after changing channel", "换台后名称显示多久", "チャンネル切替後に名前を表示する時間", "채널 변경 후 이름이 표시되는 시간", "चैनल बदलने के बाद नाम कितनी देर दिखे", "Tên kênh hiện bao lâu sau khi đổi kênh", "ชื่อช่องแสดงนานเท่าใดหลังเปลี่ยนช่อง", "Berapa lama nama tampil setelah ganti saluran");
        a("Data", "数据", "データ", "데이터", "डेटा", "Dữ liệu", "ข้อมูล", "Data");
        a("Refresh lists", "刷新列表", "一覧の更新", "목록 새로고침", "सूचियाँ रीफ़्रेश करें", "Làm mới danh sách", "รีเฟรชรายการ", "Segarkan daftar");
        a("How often the TV and radio lists are downloaded again", "电视和电台列表多久重新下载一次", "テレビとラジオの一覧を再ダウンロードする頻度", "TV 및 라디오 목록을 다시 받는 주기", "टीवी और रेडियो सूचियाँ कितनी बार दोबारा डाउनलोड हों", "Bao lâu tải lại danh sách TV và radio", "ดาวน์โหลดรายการทีวีและวิทยุใหม่บ่อยแค่ไหน", "Seberapa sering daftar TV dan radio diunduh ulang");
        a("Every %d hours", "每 %d 小时", "%d 時間ごと", "%d시간마다", "हर %d घंटे", "Mỗi %d giờ", "ทุก %d ชั่วโมง", "Setiap %d jam");
        a("Daily", "每天", "毎日", "매일", "रोज़", "Hằng ngày", "ทุกวัน", "Setiap hari");
        a("Every %d days", "每 %d 天", "%d 日ごと", "%d일마다", "हर %d दिन", "Mỗi %d ngày", "ทุก %d วัน", "Setiap %d hari");
        a("Weekly", "每周", "毎週", "매주", "हर हफ़्ते", "Hằng tuần", "ทุกสัปดาห์", "Setiap minggu");
        a("Refresh lists now", "立即刷新列表", "今すぐ一覧を更新", "지금 목록 새로고침", "अभी सूचियाँ रीफ़्रेश करें", "Làm mới danh sách ngay", "รีเฟรชรายการตอนนี้", "Segarkan daftar sekarang");
        a("Download the latest TV channels and radio stations", "下载最新的电视频道和电台", "最新のテレビチャンネルとラジオ局をダウンロード", "최신 TV 채널과 라디오 방송국 다운로드", "नवीनतम टीवी चैनल और रेडियो स्टेशन डाउनलोड करें", "Tải các kênh TV và đài radio mới nhất", "ดาวน์โหลดช่องทีวีและสถานีวิทยุล่าสุด", "Unduh saluran TV dan stasiun radio terbaru");
        a("Refresh", "刷新", "更新", "새로고침", "रीफ़्रेश", "Làm mới", "รีเฟรช", "Segarkan");
        a("Refreshing the lists…", "正在刷新列表…", "一覧を更新しています…", "목록을 새로고침하는 중…", "सूचियाँ रीफ़्रेश हो रही हैं…", "Đang làm mới danh sách…", "กำลังรีเฟรชรายการ…", "Menyegarkan daftar…");
        a("Clear favorites", "清除收藏", "お気に入りを消去", "즐겨찾기 지우기", "पसंदीदा साफ़ करें", "Xóa yêu thích", "ล้างรายการโปรด", "Hapus favorit");
        a("No favorites saved", "没有保存的收藏", "保存されたお気に入りはありません", "저장된 즐겨찾기가 없습니다", "कोई पसंदीदा सहेजा नहीं गया", "Chưa lưu mục yêu thích", "ไม่มีรายการโปรดที่บันทึกไว้", "Tidak ada favorit tersimpan");
        a("Removes all %d TV and radio favorites", "移除全部 %d 个电视和电台收藏", "テレビとラジオのお気に入り %d 件をすべて消去します", "TV 및 라디오 즐겨찾기 %d개를 모두 지웁니다", "सभी %d टीवी और रेडियो पसंदीदा हटाता है", "Xóa tất cả %d mục yêu thích TV và radio", "ลบรายการโปรดทีวีและวิทยุทั้งหมด %d รายการ", "Menghapus semua %d favorit TV dan radio");
        a("Clear", "清除", "消去", "지우기", "साफ़ करें", "Xóa", "ล้าง", "Hapus");
        a("Press OK again", "再按一次 OK", "もう一度 OK を押してください", "OK를 한 번 더 누르세요", "फिर से OK दबाएं", "Nhấn OK lần nữa", "กด OK อีกครั้ง", "Tekan OK lagi");
        a("Favorites cleared", "已清除收藏", "お気に入りを消去しました", "즐겨찾기를 지웠습니다", "पसंदीदा साफ़ कर दिए गए", "Đã xóa yêu thích", "ล้างรายการโปรดแล้ว", "Favorit dihapus");
        a("TV channels: iptv-org  ·  Radio: radio-browser.info", "电视频道：iptv-org  ·  电台：radio-browser.info", "テレビチャンネル：iptv-org  ·  ラジオ：radio-browser.info", "TV 채널: iptv-org  ·  라디오: radio-browser.info", "टीवी चैनल: iptv-org  ·  रेडियो: radio-browser.info", "Kênh TV: iptv-org  ·  Radio: radio-browser.info", "ช่องทีวี: iptv-org  ·  วิทยุ: radio-browser.info", "Saluran TV: iptv-org  ·  Radio: radio-browser.info");
        a("WorldTV hosts no video or audio; it only plays publicly listed streams.", "WorldTV 不托管任何视频或音频，只播放公开列出的直播源。", "WorldTV は動画や音声をホストしていません。公開されているストリームを再生するだけです。", "WorldTV는 영상이나 오디오를 호스팅하지 않으며 공개된 스트림만 재생합니다.", "WorldTV कोई वीडियो या ऑडियो होस्ट नहीं करता; यह सिर्फ़ सार्वजनिक रूप से सूचीबद्ध स्ट्रीम चलाता है।", "WorldTV không lưu trữ video hay âm thanh; ứng dụng chỉ phát các nguồn được công bố công khai.", "WorldTV ไม่ได้โฮสต์วิดีโอหรือเสียง แต่เล่นเฉพาะสตรีมที่เผยแพร่สาธารณะเท่านั้น", "WorldTV tidak menghosting video atau audio; aplikasi ini hanya memutar stream yang tercantum secara publik.");

        // ---- Stats
        a("Stats", "统计", "統計", "통계", "आंकड़े", "Thống kê", "สถิติ", "Statistik");
        a("Time spent watching and listening on this TV  ·  BACK to close", "这台电视上的观看和收听时间  ·  按返回关闭", "このテレビでの視聴時間  ·  戻るで閉じる", "이 TV에서 보고 들은 시간  ·  뒤로 버튼으로 닫기", "इस टीवी पर देखने और सुनने का समय  ·  बंद करने के लिए BACK", "Thời gian xem và nghe trên TV này  ·  QUAY LẠI để đóng", "เวลาที่ดูและฟังบนทีวีเครื่องนี้  ·  กด BACK เพื่อปิด", "Waktu menonton dan mendengarkan di TV ini  ·  KEMBALI untuk menutup");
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
        a("under a minute", "不到 1 分钟", "1 分未満", "1분 미만", "एक मिनट से कम", "dưới một phút", "ไม่ถึงหนึ่งนาที", "kurang dari semenit");
        a("Stats are kept only on this TV.", "统计数据仅保存在这台电视上。", "統計はこのテレビにのみ保存されます。", "통계는 이 TV에만 저장됩니다.", "आंकड़े सिर्फ़ इसी टीवी पर रहते हैं।", "Thống kê chỉ được lưu trên TV này.", "สถิติจะเก็บไว้ในทีวีเครื่องนี้เท่านั้น", "Statistik hanya disimpan di TV ini.");
        a("Clear stats", "清除统计", "統計を消去", "통계 지우기", "आंकड़े साफ़ करें", "Xóa thống kê", "ล้างสถิติ", "Hapus statistik");
        a("Clears all watching and listening times", "清除所有观看和收听时间", "すべての視聴時間を消去します", "모든 시청 및 청취 시간을 지웁니다", "देखने और सुनने का सारा समय मिटाता है", "Xóa toàn bộ thời gian xem và nghe", "ล้างเวลาดูและฟังทั้งหมด", "Menghapus semua waktu menonton dan mendengarkan");
        a("Stats cleared", "统计已清除", "統計を消去しました", "통계를 지웠습니다", "आंकड़े साफ़ कर दिए गए", "Đã xóa thống kê", "ล้างสถิติแล้ว", "Statistik dihapus");

        // ---- Updates
        a("About", "关于", "アプリについて", "정보", "जानकारी", "Giới thiệu", "เกี่ยวกับ", "Tentang");
        a("Check for updates", "检查更新", "アップデートを確認", "업데이트 확인", "अपडेट जांचें", "Kiểm tra cập nhật", "ตรวจหาอัปเดต", "Periksa pembaruan");
        a("Installed version: %s", "已安装版本：%s", "インストール済みのバージョン：%s", "설치된 버전: %s", "इंस्टॉल किया गया वर्ज़न: %s", "Phiên bản đã cài: %s", "เวอร์ชันที่ติดตั้ง: %s", "Versi terpasang: %s");
        a("Version %s is available", "有新版本 %s", "バージョン %s が利用できます", "%s 버전을 사용할 수 있습니다", "वर्ज़न %s उपलब्ध है", "Đã có phiên bản %s", "มีเวอร์ชัน %s แล้ว", "Versi %s tersedia");
        a("Check", "检查", "確認", "확인", "जांचें", "Kiểm tra", "ตรวจสอบ", "Periksa");
        a("Checking…", "正在检查…", "確認中…", "확인 중…", "जांच हो रही है…", "Đang kiểm tra…", "กำลังตรวจสอบ…", "Memeriksa…");
        a("Up to date", "已是最新版本", "最新です", "최신 버전", "नवीनतम", "Đã mới nhất", "เป็นเวอร์ชันล่าสุด", "Sudah terbaru");
        a("Install %s", "安装 %s", "%s をインストール", "%s 설치", "%s इंस्टॉल करें", "Cài %s", "ติดตั้ง %s", "Pasang %s");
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

        a("Sort lists", "列表排序", "一覧の並び順", "목록 정렬", "सूचियाँ क्रम से लगाएं", "Sắp xếp danh sách", "เรียงรายการ", "Urutkan daftar");
        a("Most popular", "最受欢迎", "人気順", "인기순", "सबसे लोकप्रिय", "Phổ biến nhất", "ยอดนิยม", "Terpopuler");
        a("A–Z", "按名称", "名前順", "이름순", "नाम से (A–Z)", "A–Z", "ตามชื่อ", "A–Z");

        // ---- On-screen key hints
        a("OK  ·  open", "OK  ·  打开", "OK  ·  開く", "OK  ·  열기", "OK  ·  खोलें", "OK  ·  mở", "OK  ·  เปิด", "OK  ·  buka");
        a("→  ·  go into the list", "→  ·  进入列表", "→  ·  一覧へ", "→  ·  목록으로", "→  ·  सूची में जाएं", "→  ·  vào danh sách", "→  ·  เข้าไปในรายการ", "→  ·  masuk ke daftar");
        a("BACK  ·  exit", "返回  ·  退出", "戻る  ·  終了", "뒤로  ·  종료", "BACK  ·  बाहर निकलें", "QUAY LẠI  ·  thoát", "BACK  ·  ออก", "KEMBALI  ·  keluar");
        a("←  ·  show the menu", "←  ·  显示菜单", "←  ·  メニューを表示", "←  ·  메뉴 표시", "←  ·  मेन्यू दिखाएं", "←  ·  hiện menu", "←  ·  แสดงเมนู", "←  ·  tampilkan menu");
        a("←  ·  back to the menu", "←  ·  回到菜单", "←  ·  メニューに戻る", "←  ·  메뉴로 돌아가기", "←  ·  मेन्यू पर लौटें", "←  ·  về menu", "←  ·  กลับไปที่เมนู", "←  ·  kembali ke menu");
        a("↑ at the top  ·  category filters", "在顶部按 ↑  ·  类别筛选", "先頭で ↑  ·  カテゴリで絞り込み", "맨 위에서 ↑  ·  카테고리 필터", "सबसे ऊपर ↑  ·  श्रेणी फ़िल्टर", "↑ ở đầu danh sách  ·  lọc theo thể loại", "กด ↑ ที่ด้านบนสุด  ·  ตัวกรองหมวดหมู่", "↑ di paling atas  ·  filter kategori");
        a("Hold ↑  ·  top of the list", "按住 ↑  ·  列表顶部", "↑ 長押し  ·  一覧の先頭へ", "↑ 길게 누르기  ·  목록 맨 위로", "↑ दबाए रखें  ·  सूची में सबसे ऊपर", "Giữ ↑  ·  lên đầu danh sách", "กด ↑ ค้าง  ·  ไปบนสุดของรายการ", "Tahan ↑  ·  ke atas daftar");
        a("Hold OK  ·  remove from this list", "按住 OK  ·  从此列表移除", "OK 長押し  ·  この一覧から削除", "OK 길게 누르기  ·  이 목록에서 삭제", "OK दबाए रखें  ·  इस सूची से हटाएं", "Giữ OK  ·  xóa khỏi danh sách này", "กด OK ค้าง  ·  ลบออกจากรายการนี้", "Tahan OK  ·  hapus dari daftar ini");
        a("← →  ·  pick a category", "← →  ·  选择类别", "← →  ·  カテゴリを選ぶ", "← →  ·  카테고리 선택", "← →  ·  श्रेणी चुनें", "← →  ·  chọn thể loại", "← →  ·  เลือกหมวดหมู่", "← →  ·  pilih kategori");
        a("OK  ·  show only this category", "OK  ·  只显示此类别", "OK  ·  このカテゴリだけ表示", "OK  ·  이 카테고리만 보기", "OK  ·  सिर्फ़ यह श्रेणी दिखाएं", "OK  ·  chỉ hiện thể loại này", "OK  ·  แสดงเฉพาะหมวดนี้", "OK  ·  tampilkan kategori ini saja");
        a("↓  ·  back to the list", "↓  ·  回到列表", "↓  ·  一覧に戻る", "↓  ·  목록으로 돌아가기", "↓  ·  सूची पर लौटें", "↓  ·  về danh sách", "↓  ·  กลับไปที่รายการ", "↓  ·  kembali ke daftar");
        a("OK  ·  switch between TV and Radio", "OK  ·  在电视和电台之间切换", "OK  ·  テレビとラジオを切り替え", "OK  ·  TV와 라디오 전환", "OK  ·  टीवी और रेडियो के बीच बदलें", "OK  ·  chuyển giữa TV và Radio", "OK  ·  สลับระหว่างทีวีและวิทยุ", "OK  ·  beralih antara TV dan Radio");
        a("↑  ·  🔍 search and 🌍 globe", "↑  ·  🔍 搜索和 🌍 地球仪", "↑  ·  🔍 検索と 🌍 地球儀", "↑  ·  🔍 검색 및 🌍 지구본", "↑  ·  🔍 खोज और 🌍 ग्लोब", "↑  ·  🔍 tìm kiếm và 🌍 quả địa cầu", "↑  ·  🔍 ค้นหาและ 🌍 ลูกโลก", "↑  ·  🔍 cari dan 🌍 globe");
        a("↓  ·  back to the menu", "↓  ·  回到菜单", "↓  ·  メニューに戻る", "↓  ·  메뉴로 돌아가기", "↓  ·  मेन्यू पर लौटें", "↓  ·  về menu", "↓  ·  กลับไปที่เมนู", "↓  ·  kembali ke menu");
        a("OK  ·  search", "OK  ·  搜索", "OK  ·  検索", "OK  ·  검색", "OK  ·  खोजें", "OK  ·  tìm kiếm", "OK  ·  ค้นหา", "OK  ·  cari");
        a("OK  ·  open the globe", "OK  ·  打开地球仪", "OK  ·  地球儀を開く", "OK  ·  지구본 열기", "OK  ·  ग्लोब खोलें", "OK  ·  mở quả địa cầu", "OK  ·  เปิดลูกโลก", "OK  ·  buka globe");
        a("↓  ·  TV / Radio switch", "↓  ·  电视 / 电台切换", "↓  ·  テレビ / ラジオ切替", "↓  ·  TV / 라디오 전환", "↓  ·  टीवी / रेडियो स्विच", "↓  ·  nút chuyển TV / Radio", "↓  ·  สวิตช์ทีวี / วิทยุ", "↓  ·  pengalih TV / Radio");
        a("Type a name, then ✓ on the keyboard", "输入名称，然后按键盘上的 ✓", "名前を入力して、キーボードの ✓", "이름을 입력한 다음 키보드의 ✓", "नाम लिखें, फिर कीबोर्ड पर ✓", "Nhập tên, rồi nhấn ✓ trên bàn phím", "พิมพ์ชื่อ แล้วกด ✓ บนแป้นพิมพ์", "Ketik nama, lalu ✓ di keyboard");
        a("↓  ·  results", "↓  ·  结果", "↓  ·  結果", "↓  ·  결과", "↓  ·  नतीजे", "↓  ·  kết quả", "↓  ·  ผลลัพธ์", "↓  ·  hasil");


        a("Radio popularity uses listener counts; TV has none, so it uses your viewing", "电台按收听次数排序；电视没有此数据，因此按你的观看记录", "ラジオは再生回数、テレビはデータがないため視聴履歴で並べます", "라디오는 청취 수, TV는 데이터가 없어 내 시청 기록을 사용합니다", "रेडियो की लोकप्रियता सुनने की संख्या से; टीवी के लिए यह डेटा नहीं, इसलिए आपका देखना गिना जाता है", "Độ phổ biến radio theo lượt nghe; TV không có dữ liệu nên dùng lịch sử xem của bạn", "ความนิยมของวิทยุใช้จำนวนการฟัง ทีวีไม่มีข้อมูล จึงใช้การดูของคุณ", "Popularitas radio memakai jumlah pendengar; TV tidak punya datanya, jadi memakai tontonan Anda");
        a("Most played by you", "你播放最多的", "よく再生する順", "내가 많이 재생한 순", "आपके सबसे ज़्यादा चलाए गए", "Bạn phát nhiều nhất", "ที่คุณเล่นบ่อยที่สุด", "Paling sering Anda putar");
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

        // ---- Radio genres
        a("Talk", "谈话", "トーク", "토크", "टॉक", "Trò chuyện", "รายการพูดคุย", "Obrolan");
        a("Pop", "流行", "ポップ", "팝", "पॉप", "Pop", "ป๊อป", "Pop");
        a("Hits & top 40", "热门 & 排行榜", "ヒット & トップ 40", "히트 & 톱 40", "हिट्स और टॉप 40", "Hit & top 40", "เพลงฮิต & ท็อป 40", "Hits & top 40");
        a("Rock", "摇滚", "ロック", "록", "रॉक", "Rock", "ร็อก", "Rock");
        a("Metal", "金属", "メタル", "메탈", "मेटल", "Metal", "เมทัล", "Metal");
        a("Country music", "乡村音乐", "カントリー", "컨트리", "कंट्री संगीत", "Nhạc đồng quê", "คันทรี", "Musik country");
        a("Oldies & classics", "怀旧 & 经典", "懐メロ & 名曲", "올디스 & 클래식", "पुराने गाने और क्लासिक", "Nhạc xưa & kinh điển", "เพลงเก่า & คลาสสิก", "Lagu lawas & klasik");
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

package com.example.core.common

object TranslationExtrasV3 {
    val ENGLISH: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Unsaved changes",
        "opt_saving" to "Saving...",
        "net_hint_zero_account_tunnel" to "Zero-account, zero-token public TCP tunneling inside non-root Termux. Only verified services that never ask for signup or API tokens are listed.",
        "tunnel_verified_no_account_note" to "Account/token-based providers (PortWarp, Portmap, Tailscale) were removed. Retired relays (bore.pub) are excluded. Only Pinggy Free TCP works with zero account or token.",
        "tunnel_no_account_badge" to "No account • No token",
        "tunnel_waiting_address" to "Waiting for Pinggy to assign a TCP host and port...",
        "domain_type_title" to "Domain Type",
        "domain_type_root" to "Root domain",
        "domain_type_subdomain" to "Subdomain",
        "domain_subdomain_preview" to "Players will join: %s",
        "domain_route_mode_title" to "Connection Path",
        "domain_route_tunnel" to "Via Tunnel (Pinggy)",
        "domain_route_direct_ip" to "Direct Public IP",
        "domain_pipeline_title" to "Traffic Flow",
        "domain_trycloudflare_note" to "Note: Cloudflare Quick Tunnels (trycloudflare.com) only support HTTP/HTTPS, not raw Minecraft TCP. Use Pinggy Free TCP or your forwarded public IP.",
        "domain_tunnel_target_placeholder" to "Tunnel host (e.g. abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "Public IPv4 (e.g. 203.0.113.10)",
        "domain_dns_only_warning" to "In Cloudflare, set Proxy status to DNS Only (grey cloud). Orange cloud proxy blocks Minecraft Java TCP traffic.",
        "domain_check_dns_button" to "Check DNS",
        "srv_check_port_btn" to "Check Port",
        "port_open" to "OPEN (Listening)",
        "port_closed" to "CLOSED (Not listening)"
    )

    val VIETNAMESE: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Chưa lưu thay đổi",
        "opt_saving" to "Đang lưu...",
        "net_hint_zero_account_tunnel" to "Tạo IP Public TCP ngay trong Termux (không root), KHÔNG cần tài khoản hay token. Chỉ hiển thị dịch vụ miễn phí đã kiểm chứng.",
        "tunnel_verified_no_account_note" to "Đã loại bỏ các dịch vụ bắt tạo tài khoản/token (PortWarp, Portmap, Tailscale) và dịch vụ ngừng hoạt động (bore.pub). Chỉ giữ lại Pinggy Free TCP không cần tài khoản/token.",
        "tunnel_no_account_badge" to "Không tài khoản • Không token",
        "tunnel_waiting_address" to "Đang chờ Pinggy cấp địa chỉ TCP và cổng...",
        "domain_type_title" to "Loại tên miền",
        "domain_type_root" to "Tên miền chính",
        "domain_type_subdomain" to "Subdomain",
        "domain_subdomain_preview" to "Người chơi sẽ kết nối tới: %s",
        "domain_route_mode_title" to "Đường dẫn kết nối",
        "domain_route_tunnel" to "Qua Tunnel (Pinggy)",
        "domain_route_direct_ip" to "IP Public trực tiếp",
        "domain_pipeline_title" to "Luồng kết nối",
        "domain_trycloudflare_note" to "Lưu ý: trycloudflare.com (Quick Tunnel) chỉ hỗ trợ HTTP/HTTPS, không chạy TCP Minecraft Java trực tiếp. Hãy dùng Pinggy Free TCP hoặc IP Public mở cổng.",
        "domain_tunnel_target_placeholder" to "Host tunnel (vd: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "IPv4 công cộng (vd: 203.0.113.10)",
        "domain_dns_only_warning" to "Trên Cloudflare, hãy chọn DNS Only (đám mây xám). Đám mây cam sẽ chặn kết nối Minecraft Java TCP.",
        "domain_check_dns_button" to "Kiểm tra DNS",
        "srv_check_port_btn" to "Kiểm tra cổng",
        "port_open" to "MỞ (Đang chạy)",
        "port_closed" to "ĐÓNG (Chưa chạy)"
    )

    private val SPANISH: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Cambios sin guardar",
        "opt_saving" to "Guardando...",
        "net_hint_zero_account_tunnel" to "Túnel TCP público en Termux sin root, sin cuenta ni token. Solo servicios verificados.",
        "tunnel_verified_no_account_note" to "Se eliminaron servicios que exigen cuenta/token (PortWarp, Portmap, Tailscale) y bore.pub (cerrado). Solo Pinggy Free TCP funciona sin cuenta ni token.",
        "tunnel_no_account_badge" to "Sin cuenta • Sin token",
        "tunnel_waiting_address" to "Esperando dirección TCP y puerto de Pinggy...",
        "domain_type_title" to "Tipo de dominio",
        "domain_type_root" to "Dominio principal",
        "domain_type_subdomain" to "Subdominio",
        "domain_subdomain_preview" to "Los jugadores entrarán por: %s",
        "domain_route_mode_title" to "Ruta de conexión",
        "domain_route_tunnel" to "Por túnel (Pinggy)",
        "domain_route_direct_ip" to "IP pública directa",
        "domain_pipeline_title" to "Flujo de tráfico",
        "domain_trycloudflare_note" to "Nota: trycloudflare.com solo admite HTTP/HTTPS, no TCP directo de Minecraft. Usa Pinggy Free TCP o IP pública.",
        "domain_tunnel_target_placeholder" to "Host del túnel (ej: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "IPv4 pública (ej: 203.0.113.10)",
        "domain_dns_only_warning" to "En Cloudflare usa solo DNS (nube gris). El proxy naranja bloquea TCP de Minecraft Java.",
        "domain_check_dns_button" to "Comprobar DNS",
        "srv_check_port_btn" to "Comprobar puerto",
        "port_open" to "ABIERTO (Escuchando)",
        "port_closed" to "CERRADO (Sin escucha)"
    )

    private val FRENCH: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Modifications non enregistrées",
        "opt_saving" to "Enregistrement...",
        "net_hint_zero_account_tunnel" to "Tunnel TCP public dans Termux sans root, sans compte ni jeton. Uniquement des services vérifiés.",
        "tunnel_verified_no_account_note" to "Les services avec compte/jeton (PortWarp, Portmap, Tailscale) et bore.pub ont été retirés. Seul Pinggy Free TCP fonctionne sans compte ni jeton.",
        "tunnel_no_account_badge" to "Sans compte • Sans jeton",
        "tunnel_waiting_address" to "En attente de l'adresse TCP et du port Pinggy...",
        "domain_type_title" to "Type de domaine",
        "domain_type_root" to "Domaine racine",
        "domain_type_subdomain" to "Sous-domaine",
        "domain_subdomain_preview" to "Les joueurs rejoindront : %s",
        "domain_route_mode_title" to "Chemin de connexion",
        "domain_route_tunnel" to "Via tunnel (Pinggy)",
        "domain_route_direct_ip" to "IP publique directe",
        "domain_pipeline_title" to "Flux réseau",
        "domain_trycloudflare_note" to "Note : trycloudflare.com ne gère que HTTP/HTTPS, pas le TCP brut de Minecraft. Utilisez Pinggy Free TCP ou une IP publique.",
        "domain_tunnel_target_placeholder" to "Hôte tunnel (ex : abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "IPv4 publique (ex : 203.0.113.10)",
        "domain_dns_only_warning" to "Sur Cloudflare, choisissez DNS seul (nuage gris). Le proxy orange bloque le TCP Minecraft Java.",
        "domain_check_dns_button" to "Vérifier DNS",
        "srv_check_port_btn" to "Vérifier port",
        "port_open" to "OUVERT (En écoute)",
        "port_closed" to "FERMÉ (Inactif)"
    )

    private val GERMAN: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Ungespeicherte Änderungen",
        "opt_saving" to "Speichern...",
        "net_hint_zero_account_tunnel" to "Öffentlicher TCP-Tunnel in Termux ohne Root, ohne Konto und ohne Token.",
        "tunnel_verified_no_account_note" to "Konto-/Token-Dienste (PortWarp, Portmap, Tailscale) und bore.pub wurden entfernt. Nur Pinggy Free TCP läuft ohne Konto oder Token.",
        "tunnel_no_account_badge" to "Kein Konto • Kein Token",
        "tunnel_waiting_address" to "Warte auf TCP-Host und Port von Pinggy...",
        "domain_type_title" to "Domain-Typ",
        "domain_type_root" to "Hauptdomain",
        "domain_type_subdomain" to "Subdomain",
        "domain_subdomain_preview" to "Spieler verbinden sich mit: %s",
        "domain_route_mode_title" to "Verbindungsweg",
        "domain_route_tunnel" to "Über Tunnel (Pinggy)",
        "domain_route_direct_ip" to "Direkte öffentliche IP",
        "domain_pipeline_title" to "Datenfluss",
        "domain_trycloudflare_note" to "Hinweis: trycloudflare.com unterstützt nur HTTP/HTTPS, kein Minecraft-TCP. Nutze Pinggy Free TCP oder eine öffentliche IP.",
        "domain_tunnel_target_placeholder" to "Tunnel-Host (z. B. abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "Öffentliche IPv4 (z. B. 203.0.113.10)",
        "domain_dns_only_warning" to "In Cloudflare auf Nur DNS (graue Wolke) stellen. Oranger Proxy blockiert Minecraft Java TCP.",
        "domain_check_dns_button" to "DNS prüfen",
        "srv_check_port_btn" to "Port prüfen",
        "port_open" to "OFFEN (Aktiv)",
        "port_closed" to "GESCHLOSSEN (Inaktiv)"
    )

    private val PORTUGUESE: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Alterações não salvas",
        "opt_saving" to "Salvando...",
        "net_hint_zero_account_tunnel" to "Túnel TCP público no Termux sem root, sem conta e sem token. Apenas serviços verificados.",
        "tunnel_verified_no_account_note" to "Serviços com conta/token (PortWarp, Portmap, Tailscale) e bore.pub foram removidos. Apenas Pinggy Free TCP funciona sem conta ou token.",
        "tunnel_no_account_badge" to "Sem conta • Sem token",
        "tunnel_waiting_address" to "Aguardando endereço TCP e porta do Pinggy...",
        "domain_type_title" to "Tipo de domínio",
        "domain_type_root" to "Domínio principal",
        "domain_type_subdomain" to "Subdomínio",
        "domain_subdomain_preview" to "Jogadores entrarão por: %s",
        "domain_route_mode_title" to "Rota de conexão",
        "domain_route_tunnel" to "Via túnel (Pinggy)",
        "domain_route_direct_ip" to "IP público direto",
        "domain_pipeline_title" to "Fluxo de tráfego",
        "domain_trycloudflare_note" to "Nota: trycloudflare.com suporta apenas HTTP/HTTPS, não TCP direto de Minecraft. Use Pinggy Free TCP ou IP público.",
        "domain_tunnel_target_placeholder" to "Host do túnel (ex.: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "IPv4 público (ex.: 203.0.113.10)",
        "domain_dns_only_warning" to "No Cloudflare use Apenas DNS (nuvem cinza). A nuvem laranja bloqueia TCP do Minecraft Java.",
        "domain_check_dns_button" to "Verificar DNS",
        "srv_check_port_btn" to "Verificar porta",
        "port_open" to "ABERTA (Ouvindo)",
        "port_closed" to "FECHADA (Inativa)"
    )

    private val RUSSIAN: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "Несохранённые изменения",
        "opt_saving" to "Сохранение...",
        "net_hint_zero_account_tunnel" to "Публичный TCP-туннель в Termux без root, аккаунта и токена. Только проверенные сервисы.",
        "tunnel_verified_no_account_note" to "Сервисы с аккаунтом/токеном (PortWarp, Portmap, Tailscale) и закрытый bore.pub удалены. Работает только Pinggy Free TCP без аккаунта и токена.",
        "tunnel_no_account_badge" to "Без аккаунта • Без токена",
        "tunnel_waiting_address" to "Ожидание TCP-адреса и порта от Pinggy...",
        "domain_type_title" to "Тип домена",
        "domain_type_root" to "Основной домен",
        "domain_type_subdomain" to "Поддомен",
        "domain_subdomain_preview" to "Адрес для игроков: %s",
        "domain_route_mode_title" to "Маршрут подключения",
        "domain_route_tunnel" to "Через туннель (Pinggy)",
        "domain_route_direct_ip" to "Прямой публичный IP",
        "domain_pipeline_title" to "Схема трафика",
        "domain_trycloudflare_note" to "Примечание: trycloudflare.com работает только по HTTP/HTTPS, а не с TCP Minecraft. Используйте Pinggy Free TCP или публичный IP.",
        "domain_tunnel_target_placeholder" to "Хост туннеля (напр. abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "Публичный IPv4 (напр. 203.0.113.10)",
        "domain_dns_only_warning" to "В Cloudflare выберите Только DNS (серое облако). Прокси блокирует TCP Minecraft Java.",
        "domain_check_dns_button" to "Проверить DNS",
        "srv_check_port_btn" to "Проверить порт",
        "port_open" to "ОТКРЫТ (Слушает)",
        "port_closed" to "ЗАКРЫТ (Не слушает)"
    )

    private val JAPANESE: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "未保存の変更があります",
        "opt_saving" to "保存中...",
        "net_hint_zero_account_tunnel" to "root不要・アカウント不要・トークン不要のTermux TCPトンネル。検証済みのみ表示。",
        "tunnel_verified_no_account_note" to "アカウント/トークン必須のサービス(PortWarp, Portmap, Tailscale)と終了したbore.pubは削除しました。Pinggy Free TCPのみ利用可能です。",
        "tunnel_no_account_badge" to "アカウント不要 • トークン不要",
        "tunnel_waiting_address" to "PinggyのTCPホストとポート割り当て待機中...",
        "domain_type_title" to "ドメイン種別",
        "domain_type_root" to "ルートドメイン",
        "domain_type_subdomain" to "サブドメイン",
        "domain_subdomain_preview" to "参加アドレス: %s",
        "domain_route_mode_title" to "接続経路",
        "domain_route_tunnel" to "トンネル経由 (Pinggy)",
        "domain_route_direct_ip" to "パブリックIP直接",
        "domain_pipeline_title" to "通信フロー",
        "domain_trycloudflare_note" to "注意: trycloudflare.comはHTTP/HTTPS専用でMinecraft JavaのTCPには対応しません。Pinggy Free TCPまたはIP公開を使ってください。",
        "domain_tunnel_target_placeholder" to "トンネルホスト (例: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "パブリックIPv4 (例: 203.0.113.10)",
        "domain_dns_only_warning" to "Cloudflareでは「DNSのみ」(灰色の雲)を選択してください。プロキシはMinecraft TCPを遮断します。",
        "domain_check_dns_button" to "DNS確認",
        "srv_check_port_btn" to "ポート確認",
        "port_open" to "開放 (待受中)",
        "port_closed" to "閉鎖 (未起動)"
    )

    private val CHINESE_SIMPLIFIED: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "有未保存的更改",
        "opt_saving" to "保存中...",
        "net_hint_zero_account_tunnel" to "无需 root、无需账号、无需令牌的 Termux 公网 TCP 隧道，仅保留已验证服务。",
        "tunnel_verified_no_account_note" to "已移除需要账号/令牌的服务（PortWarp、Portmap、Tailscale）以及停运的 bore.pub，仅保留免账号免令牌的 Pinggy Free TCP。",
        "tunnel_no_account_badge" to "免账号 • 免令牌",
        "tunnel_waiting_address" to "正在等待 Pinggy 分配 TCP 地址和端口...",
        "domain_type_title" to "域名类型",
        "domain_type_root" to "主域名",
        "domain_type_subdomain" to "子域名",
        "domain_subdomain_preview" to "玩家连接地址：%s",
        "domain_route_mode_title" to "连接路径",
        "domain_route_tunnel" to "通过隧道 (Pinggy)",
        "domain_route_direct_ip" to "直连公网 IP",
        "domain_pipeline_title" to "流量走向",
        "domain_trycloudflare_note" to "提示：trycloudflare.com 仅支持 HTTP/HTTPS，不支持 Minecraft 原生 TCP。请使用 Pinggy Free TCP 或公网 IP。",
        "domain_tunnel_target_placeholder" to "隧道主机（如 abc.a.pinggy.link）",
        "domain_ip_target_placeholder" to "公网 IPv4（如 203.0.113.10）",
        "domain_dns_only_warning" to "在 Cloudflare 中请设置为“仅 DNS”（灰色云朵），橙色代理会拦截 Minecraft Java TCP。",
        "domain_check_dns_button" to "检测 DNS",
        "srv_check_port_btn" to "检测端口",
        "port_open" to "已开放（监听中）",
        "port_closed" to "已关闭（未监听）"
    )

    private val CHINESE_TRADITIONAL: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "有未儲存的變更",
        "opt_saving" to "儲存中...",
        "net_hint_zero_account_tunnel" to "免 root、免帳號、免權杖的 Termux 公網 TCP 通道，僅保留已驗證服務。",
        "tunnel_verified_no_account_note" to "已移除需要帳號/權杖的服務（PortWarp、Portmap、Tailscale）以及停運的 bore.pub，僅保留免帳號免權杖的 Pinggy Free TCP。",
        "tunnel_no_account_badge" to "免帳號 • 免權杖",
        "tunnel_waiting_address" to "正在等待 Pinggy 分配 TCP 位址與連接埠...",
        "domain_type_title" to "網域類型",
        "domain_type_root" to "主網域",
        "domain_type_subdomain" to "子網域",
        "domain_subdomain_preview" to "玩家連線位址：%s",
        "domain_route_mode_title" to "連線路徑",
        "domain_route_tunnel" to "透過通道 (Pinggy)",
        "domain_route_direct_ip" to "直連公網 IP",
        "domain_pipeline_title" to "流量走向",
        "domain_trycloudflare_note" to "提示：trycloudflare.com 僅支援 HTTP/HTTPS，不支援 Minecraft 原生 TCP。請使用 Pinggy Free TCP 或公網 IP。",
        "domain_tunnel_target_placeholder" to "通道主機（如 abc.a.pinggy.link）",
        "domain_ip_target_placeholder" to "公網 IPv4（如 203.0.113.10）",
        "domain_dns_only_warning" to "在 Cloudflare 中請設為「僅 DNS」（灰色雲朵），橘色代理會攔截 Minecraft Java TCP。",
        "domain_check_dns_button" to "檢查 DNS",
        "srv_check_port_btn" to "檢查連接埠",
        "port_open" to "已開放（監聽中）",
        "port_closed" to "已關閉（未監聽）"
    )

    private val KOREAN: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "저장되지 않은 변경 사항",
        "opt_saving" to "저장 중...",
        "net_hint_zero_account_tunnel" to "비루팅 Termux에서 계정·토큰 없이 쓰는 공용 TCP 터널입니다. 검증된 서비스만 표시됩니다.",
        "tunnel_verified_no_account_note" to "계정/토큰이 필요한 서비스(PortWarp, Portmap, Tailscale)와 종료된 bore.pub을 제외했습니다. Pinggy Free TCP만 무료·무계정으로 작동합니다.",
        "tunnel_no_account_badge" to "무계정 • 무토큰",
        "tunnel_waiting_address" to "Pinggy에서 TCP 주소와 포트를 기다리는 중...",
        "domain_type_title" to "도메인 유형",
        "domain_type_root" to "루트 도메인",
        "domain_type_subdomain" to "서브도메인",
        "domain_subdomain_preview" to "플레이어 접속 주소: %s",
        "domain_route_mode_title" to "연결 경로",
        "domain_route_tunnel" to "터널 경유 (Pinggy)",
        "domain_route_direct_ip" to "공용 IP 직접 연결",
        "domain_pipeline_title" to "트래픽 흐름",
        "domain_trycloudflare_note" to "참고: trycloudflare.com은 HTTP/HTTPS 전용이며 Minecraft TCP를 지원하지 않습니다. Pinggy Free TCP 또는 공용 IP를 사용하세요.",
        "domain_tunnel_target_placeholder" to "터널 호스트 (예: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "공용 IPv4 (예: 203.0.113.10)",
        "domain_dns_only_warning" to "Cloudflare에서 'DNS 전용'(회색 구름)으로 설정하세요. 주황색 프록시는 Minecraft TCP를 차단합니다.",
        "domain_check_dns_button" to "DNS 확인",
        "srv_check_port_btn" to "포트 확인",
        "port_open" to "열림 (수신 중)",
        "port_closed" to "닫힘 (미실행)"
    )

    private val ARABIC: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "تغييرات غير محفوظة",
        "opt_saving" to "جارٍ الحفظ...",
        "net_hint_zero_account_tunnel" to "نفق TCP عام في Termux بدون روت وبدون حساب أو رمز. خدمات موثّقة فقط.",
        "tunnel_verified_no_account_note" to "تمت إزالة الخدمات التي تطلب حساباً أو رمزاً (PortWarp, Portmap, Tailscale) وخدمة bore.pub المتوقفة. يعمل Pinggy Free TCP فقط بدون حساب أو رمز.",
        "tunnel_no_account_badge" to "بدون حساب • بدون رمز",
        "tunnel_waiting_address" to "بانتظار تخصيص عنوان ومنفذ TCP من Pinggy...",
        "domain_type_title" to "نوع النطاق",
        "domain_type_root" to "نطاق رئيسي",
        "domain_type_subdomain" to "نطاق فرعي",
        "domain_subdomain_preview" to "سينضم اللاعبون عبر: %s",
        "domain_route_mode_title" to "مسار الاتصال",
        "domain_route_tunnel" to "عبر النفق (Pinggy)",
        "domain_route_direct_ip" to "IP عام مباشر",
        "domain_pipeline_title" to "مسار الحركة",
        "domain_trycloudflare_note" to "ملاحظة: trycloudflare.com يدعم HTTP/HTTPS فقط ولا يدعم TCP الخاص بماينكرافت. استخدم Pinggy Free TCP أو IP عام.",
        "domain_tunnel_target_placeholder" to "مضيف النفق (مثال: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "IPv4 عام (مثال: 203.0.113.10)",
        "domain_dns_only_warning" to "في Cloudflare اختر DNS فقط (السحابة الرمادية). البروكسي البرتقالي يحظر اتصال Minecraft TCP.",
        "domain_check_dns_button" to "فحص DNS",
        "srv_check_port_btn" to "فحص المنفذ",
        "port_open" to "مفتوح (يعمل)",
        "port_closed" to "مغلق (لا يستجيب)"
    )

    private val HINDI: Map<String, String> = mapOf(
        "opt_unsaved_changes" to "सहेजे नहीं गए बदलाव",
        "opt_saving" to "सहेजा जा रहा है...",
        "net_hint_zero_account_tunnel" to "बिना रूट Termux में बिना खाते और बिना टोकन के पब्लिक TCP टनल। केवल सत्यापित सेवाएँ।",
        "tunnel_verified_no_account_note" to "खाता/टोकन मांगने वाली सेवाएँ (PortWarp, Portmap, Tailscale) और बंद bore.pub हटा दिए गए हैं। केवल Pinggy Free TCP बिना खाते/टोकन के चलता है।",
        "tunnel_no_account_badge" to "बिना खाता • बिना टोकन",
        "tunnel_waiting_address" to "Pinggy से TCP पता और पोर्ट मिलने की प्रतीक्षा...",
        "domain_type_title" to "डोमेन प्रकार",
        "domain_type_root" to "मुख्य डोमेन",
        "domain_type_subdomain" to "सबडोमेन",
        "domain_subdomain_preview" to "खिलाड़ी इससे जुड़ेंगे: %s",
        "domain_route_mode_title" to "कनेक्शन मार्ग",
        "domain_route_tunnel" to "टनल के ज़रिए (Pinggy)",
        "domain_route_direct_ip" to "सीधा पब्लिक IP",
        "domain_pipeline_title" to "ट्रैफ़िक प्रवाह",
        "domain_trycloudflare_note" to "नोट: trycloudflare.com केवल HTTP/HTTPS सपोर्ट करता है, Minecraft TCP नहीं। Pinggy Free TCP या पब्लिक IP उपयोग करें।",
        "domain_tunnel_target_placeholder" to "टनल होस्ट (उदा: abc.a.pinggy.link)",
        "domain_ip_target_placeholder" to "पब्लिक IPv4 (उदा: 203.0.113.10)",
        "domain_dns_only_warning" to "Cloudflare में 'केवल DNS' (ग्रे क्लाउड) चुनें। ऑरेंज प्रॉक्सी Minecraft TCP को रोकता है।",
        "domain_check_dns_button" to "DNS जांचें",
        "srv_check_port_btn" to "पोर्ट जांचें",
        "port_open" to "खुला (चालू)",
        "port_closed" to "बंद (निष्क्रिय)"
    )

    fun forCode(code: String): Map<String, String> = when (code.lowercase()) {
        "en" -> ENGLISH
        "vi" -> VIETNAMESE
        "es" -> SPANISH
        "fr" -> FRENCH
        "de" -> GERMAN
        "pt" -> PORTUGUESE
        "ru" -> RUSSIAN
        "ja" -> JAPANESE
        "zh-hans" -> CHINESE_SIMPLIFIED
        "zh-hant" -> CHINESE_TRADITIONAL
        "ko" -> KOREAN
        "ar" -> ARABIC
        "hi" -> HINDI
        else -> ENGLISH
    }
}

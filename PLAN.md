# Proje Planı: Turnless Memory (çok oyunculu, sırasız hafıza oyunu)

CMPE436 dönem projesi. Android istemci + çok thread'li Java sunucu.
Amaç: basit kalmak, her parçayı derste gördüğümüz bir kavrama bağlamak, sunumda savunabilmek.

---

## 1. Verilen kararlar

| Konu | Karar |
| --- | --- |
| Sunucu nerede | Laptop. Telefonlar laptopla aynı ağda (hotspot). App'te sunucu IP alanı var. |
| Sunucu eşzamanlılığı | Sadece ders araçları: `Thread`, `synchronized`, `wait/notify(All)`, `Util.mySleep/myWait`. `java.util.concurrent`, `volatile`, atomics yok. |
| Android dili | Kotlin |
| Oda boyutu | 2–4 oyuncu, 4x6 grid = 24 kart = 12 çift (3 tanesi power-up çifti) |
| AI log | Yok |

Benim seçtiğim varsayılanlar (istersen değiştiririz):

- Sunucu–istemci iletişimi **TCP soket + satır tabanlı metin protokolü** (Lecture 4-2'deki `ServerSocket` / `BufferedReader.readLine` örnekleri gibi). RMI yok: Android'de RMI desteklenmiyor.
- Android arayüzü **Jetpack Compose** (Kotlin'de en az kodla grid çizmenin yolu). Tek Activity, 4 ekran.
- İstemcide de düz thread'ler: bir okuyucu thread, bir gönderici thread. "Sadece ders araçları" kuralı sunucu için; istemcide gerekirse Kotlin'in basit kuyruğunu kullanırız.
- Build: Gradle (Android), sunucu için düz `javac` + küçük bir `run.sh`.
- Git: `project/` içinde repo, her adımda anlamlı commit.

---

## 2. Oyun kuralları (ilk sürüm)

- Host oda kurar, 4 harfli **oda kodu** alır (ör. `KPZT`). Diğerleri kodla katılır. Host "Start" der.
- Maç **90 saniye** sürer ya da tüm çiftler toplanınca biter.
- **Sıra yok.** Herkes aynı grid'e aynı anda dokunur.
- Bir oyuncu aynı anda en fazla **2 kart** açık tutabilir.
- Açılan her kart **herkese** gösterilir (kim açtıysa onun rengiyle çerçeveli).
- 2. kart:
  - **Eşleşirse:** çift toplanır, oyuncuya +1 puan, kartlar griddan kalkar.
  - **Eşleşmezse:** kartlar 1 sn herkese açık kalır, sonra kapanır. Oyuncu **1,5 sn kilitlenir** (dokunamaz).
- Tek kart açıp beklersen 3 sn sonra kart kendiliğinden kapanır (kart rehin tutulamasın).
- Başkasının açık tuttuğu ya da toplanmış bir karta dokunmak **reddedilir**.
- **Aynı karta aynı anda iki kişi dokunursa sadece biri alır.** Diğeri "reddedildi" geri bildirimi görür.
- **Power-up çiftleri** (3 tane, normal çift gibi eşleştirilir, +1 puan ve efekt verir):
  - **PEEK:** 1,5 sn boyunca kapalı kartların hepsini sadece sen görürsün.
  - **FREEZE:** Senden başka en yüksek puanlı oyuncu 3 sn donar.
  - **STEAL:** Rakipler arasında en yüksek puanlı oyuncudan 1 puan alırsın (puanı 0 değilse).
- Bitişte ortak skor tablosu gösterilir.

Kapsam dışı (ilk sürümde yok): hesap/giriş, kalıcı kayıt, kopan bağlantıya geri dönme, ses, animasyon cilası.

---

## 3. Mimari

```
 Telefon (Kotlin)                          Laptop (Java sunucu)
 ┌──────────────────┐   TCP, metin satırları   ┌───────────────────────────────┐
 │ UI (Compose)     │  ───── FLIP 7 ─────────▶ │ ClientHandler thread (okur)   │
 │ Reader thread    │                          │        │ room.flip(p, 7)       │
 │ Sender thread    │  ◀── REVEAL 7 ... ────── │        ▼                       │
 └──────────────────┘                          │ Room (monitor, synchronized)  │
                                               │        │ olay → her oyuncunun  │
                                               │        ▼  Outbox'ına konur     │
                                               │ ClientWriter thread (yazar)   │
                                               │ RoomTicker thread (zamanlayıcı)│
                                               └───────────────────────────────┘
```

**Sunucu otoriterdir:** gerçek oyun durumu sadece sunucuda. Telefonlar sadece niyet gönderir (`FLIP 7`) ve sunucunun yayınladığı olayları uygular. Kapalı kartların sembolleri hiçbir telefona gönderilmez (PEEK hariç), yani hile yapılamaz.

---

## 4. Sunucu tasarımı

### Sınıflar

| Sınıf | Görev |
| --- | --- |
| `GameServer` | `main`: `ServerSocket.accept()` döngüsü. Her bağlantı için bir `ClientHandler` thread'i başlatır. |
| `ClientHandler` | Bir oyuncunun soketinden satır okur, komutu çözer, `Lobby` / `Room` metodlarını çağırır. |
| `Outbox` | Oyuncu başına giden mesaj kuyruğu. Lecture 3'teki **bounded buffer monitörü** (`synchronized` + `wait/notifyAll`). |
| `ClientWriter` | Oyuncu başına bir thread. `Outbox`'tan alır, sokete yazar. |
| `Lobby` | Oda kodu → `Room` eşlemesi. `synchronized` metodlar (oda kur, koda göre bul). |
| `Room` | Oyunun kendisi. **Bütün oyun durumunu tutan tek monitör.** `join`, `start`, `flip`, `tick`, `leave` hepsi `synchronized`. |
| `RoomTicker` | Oda başına bir thread. 100 ms'de bir `room.tick(now)` çağırır: yanlış çiftleri kapatır, kilit/dondurma sürelerini bitirir, süreyi yayınlar, maçı bitirir. |
| `Card`, `Player` | Düz veri sınıfları (sadece `Room` kilidi altında değişir). |

### Eşzamanlılık kararları ve dersle bağlantıları

1. **Her oda tek bir monitör (Lecture 3).** Kart çevirme, eşleşme, puan, power-up hep `Room` kilidi altında. "İki kişi aynı karta dokundu" sorunu böylece çözülür: `flip` metodlarından biri önce kilidi alır, kartı `HELD` yapar. İkincisi kilidi aldığında kart artık `HIDDEN` değildir ve reddedilir. Bu bir **critical section** (Lecture 2) ve **atomik işlem** (Lecture 3 "Issue 2"): "kart kapalı mı?" kontrolü ile "kartı al" adımı aynı kilit altında.
2. **Hiçbir pair iki kez toplanamaz.** Değişmez (invariant): bir kart `COLLECTED` olduktan sonra bir daha değişmez ve `toplam puan = toplanan çift sayısı` (STEAL toplamı değiştirmez, sadece taşır). Raporda Peterson ispatları gibi ispatlayacağız.
3. **Yavaş telefon odayı kilitlemesin: Outbox + yazıcı thread (Lecture 3 producer/consumer).** `Room` kilidi altındayken sokete doğrudan yazmıyoruz. Olayı her oyuncunun `Outbox`'ına koyuyoruz (hızlı), yazmayı oyuncunun kendi `ClientWriter` thread'i yapıyor. Outbox dolarsa (oyuncu çok yavaş/kopmuş) o oyuncuyu düşürüyoruz, oda beklemez.
4. **Deadlock yok: sabit kilit sırası (Lecture 4-1).** Kilitler hep aynı sırayla alınır: `Lobby` → `Room` → `Outbox`. Tersine hiçbir yerde alınmaz, dolayısıyla döngüsel bekleme (circular wait) oluşamaz. STEAL/FREEZE iki oyuncuyu etkilese de ikisi aynı `Room` kilidi altında, oyuncu başına ayrı kilit yok.
5. **`while` ile bekleme (Lecture 3, Java-style monitor).** `Outbox.take()` `while (boş) wait()` kullanır. HW1-B'deki IF_INSTEAD_OF_WHILE hatasını yapmıyoruz.
6. **Tek sıra (total order) (Lecture 10).** Oda her olaya artan bir sıra numarası (`seq`) verir. Olaylar oda kilidi altında üretildiği için sunucu **merkezi bir sequencer** gibi çalışır (Lecture 6'daki centralized algoritma / Lecture 10'daki centralized total ordering). TCP her bağlantıda FIFO sağladığı için (Lecture 4-2) her telefon olayları aynı sırayla görür, herkesin grid'i aynı duruma varır.

### Thread sayısı

Bağlantı başına 2 (okur + yazar), oda başına 1 (ticker), artı `main`. 4 kişilik 10 oda ≈ 91 thread. Bu ölçek için yeterli ve anlatması kolay.

---

## 5. Protokol (metin satırları)

İstemci → sunucu:

```
HELLO <isim>
CREATE
JOIN <kod>
START
FLIP <kartIndex>
LEAVE
```

Sunucu → istemci:

```
WELCOME <oyuncuId>
ROOM <kod> <hostId>
PLAYERS <id>:<isim>:<puan>,...
STARTED <satır> <sütun> <saniye>
REVEAL <seq> <kart> <sembol> <oyuncuId>
HIDE <seq> <kart1> <kart2>
MATCH <seq> <kart1> <kart2> <oyuncuId>
REJECT <kart> <sebep>          (sadece isteyene)
LOCK <seq> <oyuncuId> <ms>
FREEZE <seq> <oyuncuId> <ms>
STEAL <seq> <kimden> <kime>
PEEK <kart>:<sembol>,...       (sadece PEEK kazanana)
SCORE <seq> <id>:<puan>,...
TIME <kalanSaniye>
END <id>:<isim>:<puan>,...
ERROR <mesaj>
```

`nc <laptop-ip> 5050` ile elle test edilebilir. Hata ayıklamayı ve sunumda göstermeyi kolaylaştırır.

---

## 6. Android istemci (Kotlin, Compose)

Ekranlar:

1. **Giriş:** isim, sunucu IP'si (son girilen hatırlanır), "Oda kur" / "Koda katıl".
2. **Lobi:** oda kodu büyük harflerle, oyuncu listesi, host için "Başlat".
3. **Oyun:** 4x6 kart grid'i, kalan süre, canlı skor tablosu, durum şeridi ("Kilitlisin 1.5 sn", "Dondun!", "PEEK").
4. **Sonuç:** final skor tablosu, "Lobiye dön".

İstemci içi:

- `Connection`: soketi açar. **Reader thread** satırları okur, ana thread'e iletir. **Sender thread** gönderilecek komutları sırayla yazar (Android'de ağ işlemi ana thread'de yapılamaz).
- `GameState`: sunucudan gelen olayları sırayla uygulayan basit durum nesnesi. Compose ekranı bunu çizer.
- İstemci kendi başına karar vermez: kartı sadece `REVEAL` gelince açar.

APK: debug imzalı APK yeterli (sınıfa dağıtmak için). Gerekirse release imzalarız.

---

## 7. Test ve deneyler (sunumdaki "Experimental results")

Ödevlerdeki gibi: tekrarlı çalıştırma, CSV, ortalama ve yayılım. Hepsi Java bot istemcileriyle (telefona gerek yok).

| # | Deney | Ne gösterir |
| --- | --- | --- |
| E1 | **Doğruluk, yük altında:** 4 botlu N oda (N = 1, 10, 50), botlar rastgele kartlara çok hızlı dokunur. Her maçtan sonra invariant kontrolü: çift kez toplanan kart yok, puan toplamı = toplanan çift, her botun son grid'i sunucuyla aynı. 30 tekrar → CSV. | Monitör tasarımı doğru. |
| E2 | **Aynı anda aynı kart:** 4 bot aynı anda aynı karta dokunur, 1000 tur. Her turda tam 1 kazanan olmalı. | Çakışma çözümü. |
| E3 | **Güvensiz sürüm karşılaştırması:** sunucuyu `--unsafe` bayrağıyla çalıştır (`flip` senkronize değil + kontrolle alma arasına küçük bir `mySleep`, HW1-A demosu gibi). Aynı E1/E2 testlerinde çift toplama ve çoklu kazanan sayısı. | Kilit olmazsa yarış gerçekten oluyor (HW1/HW2 tarzı kanıt). |
| E4 | **Gecikme:** `FLIP` gönderilmesinden `REVEAL` gelmesine kadar süre, oda sayısına göre (1 / 10 / 50 / 100). Ortalama ve p95. | Ölçeklenme. |
| E5 | **Yavaş istemci:** bir bot okumayı yavaşlatır. Outbox'lı sürümde diğerlerinin gecikmesi değişmez. Doğrudan yazan sürümde artar. | Outbox + yazıcı thread kararının gerekçesi. |

Sonuçlar `experiments/` altında CSV + basit grafik olarak durur, sunuma oradan girer.

---

## 8. Klasör yapısı

```
project/
  PLAN.md
  README.md                 nasıl çalıştırılır
  server/
    src/                    GameServer, ClientHandler, Lobby, Room, Outbox, ...
    run.sh                  derle + çalıştır
  bots/
    src/                    BotClient, StressTest, ContentionTest, LatencyTest
  android/                  Gradle projesi (Kotlin, Compose)
  experiments/              CSV'ler, grafikler, deney scriptleri
  presentation/             slaytlar + demo senaryosu
```

---

## 9. Yol haritası

Her adımın sonunda sana kısa bir özet ve "ne kontrol etmelisin" listesi vereceğim. Sen onaylamadan sonraki adıma geçmeyeceğim.

| Adım | İş | Bitti sayılır, eğer |
| --- | --- | --- |
| M0 | Klasör yapısı, git, README | `run.sh` boş sunucuyu başlatıyor |
| M1 | Sunucu çekirdeği: Lobby, Room, flip/match/lock, Outbox, Ticker | İki `nc` penceresiyle oda kurup oynanabiliyor |
| M2 | Bot istemci + E1/E2 testleri | Testler geçiyor, invariant ihlali yok |
| M3 | Android: giriş, lobi, oyun ekranı, bağlantı | Emülatör + telefon aynı odada oynuyor |
| M4 | Power-up'lar, süre, skor tablosu, sonuç ekranı | Tüm kurallar çalışıyor |
| M5 | APK, hotspot ile gerçek telefon testi | 2–4 telefonla sorunsuz maç |
| M6 | Deneyler E1–E5, CSV + grafikler | Sonuçlar `experiments/` içinde |
| M7 | Sunum (15–20 slayt) + demo senaryosu | Prova yapılmış |

---

## 10. Sunum eşlemesi (25 dk, 15–20 slayt)

| Bölüm | Slayt | İçerik |
| --- | --- | --- |
| Motivation | 2 | Sırasız oyunda gerçek bir yarış durumu var: "aynı karta aynı anda". |
| Novel contribution | 2 | Klasik hafıza oyununu sırasız ve gerçek zamanlı yapmak. Eşzamanlılık çakışmasını oyun mekaniğine dönüştürmek. Doğruluğun ölçülmüş kanıtı. |
| Project description | 3 | Kurallar, ekranlar, power-up'lar. |
| Source code description | 4–5 | Mimari şema, thread modeli, Room monitörü, Outbox, kilit sırası, protokol, ders kavramı eşlemesi. |
| Experimental results | 3–4 | E1–E5 tabloları/grafikleri, güvenli ve güvensiz karşılaştırması. |
| Demo | 1 + canlı | Hotspot'ta 2–3 telefonla canlı maç, aynı karta aynı anda dokunma gösterisi. |
| Conclusions | 1 | Neler öğrenildi, sınırlar, gelecek işler. |

---

## 11. Riskler

- **Hotspot / güvenlik duvarı:** macOS güvenlik duvarı Java'nın gelen bağlantılarını engelleyebilir. Ayrıca sınıf arkadaşları APK'yı ancak senin hotspot'una bağlıyken deneyebilir. Demo öncesi kontrol listesi hazırlayacağız.
- **Gecikme adaleti:** "Aynı anda" dokunuşlarda kazananı ağ gecikmesi belirler, gerçek dokunma zamanı değil. Bunu sunumda açıkça söyleyeceğiz (dağıtık sistemde global saat yok, Lecture 5-2). Kazanan, sunucuya önce ulaşan.
- **Zaman:** Teslim tarihine göre M6/M7'yi sıkıştırabiliriz. Teslim tarihini bilmem iyi olur.

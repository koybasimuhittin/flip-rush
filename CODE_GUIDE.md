# Flip Rush – Kod Rehberi

Bu rehber, demoda ve sunumda bilmen gereken yerleri gösterir. Kodun tamamını ezberlemene gerek yok: eşzamanlılıkla ilgili çekirdek yaklaşık 150 satır.

## 1. Büyük resim

```
Telefon (Kotlin)                          Laptop (Java sunucu)
  UI  ──FLIP 7──▶  sender thread ──TCP──▶  ClientHandler thread (okur)
                                                │ room.flip(p, 7)
                                                ▼
                                           Room  (tek monitör, synchronized)
                                                │ olayı her oyuncunun Outbox'ına koyar
                                                ▼
  UI ◀──REVEAL──  reader thread ◀──TCP──   ClientWriter thread (yazar)
                                           RoomTicker thread (zamanlayıcı)
```

- Sunucu otoriter: oyunun gerçek durumu sadece sunucuda. Telefon sadece niyet gönderir (`FLIP 7`) ve gelen olayları uygular.
- Sunucudaki thread'ler: `main` (accept), telefon başına 2 (`ClientHandler` okur, `ClientWriter` yazar), oda başına 1 (`RoomTicker`).
- Kullanılan araçlar sadece derstekiler: `Thread`, `synchronized`, `wait/notifyAll`. `java.util.concurrent` yok.

## 2. Bir kart çevirmenin yolculuğu

1. Telefonda karta dokunulur: [Game.kt:64](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt#L64) `FLIP 7` satırını kuyruğa koyar. Gönderici thread bunu sokete yazar ([Connection.kt:34](android/app/src/main/java/edu/boun/cmpe436/memory/Connection.kt#L34)).
2. Sunucuda o telefonun `ClientHandler` thread'i satırı okur ([ClientHandler.java:59](server/src/ClientHandler.java#L59)) ve `room.flip(...)` çağırır.
3. [Room.java:96](server/src/Room.java#L96) `flip`: **tek kilit altında** önce kontrol (`checkFlip`, satır 130), sonra alma (`takeCard`, satır 148).
4. `takeCard` olayı `broadcast` ile her oyuncunun `Outbox`'ına koyar (satır 320). Bu işlem hiç beklemez.
5. Her oyuncunun `ClientWriter` thread'i kendi Outbox'ından alıp sokete yazar ([ClientWriter.java:18](server/src/ClientWriter.java#L18)).
6. Telefonun okuyucu thread'i satırı alır, UI thread'ine geçirir ([Game.kt:94](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt#L94)) ve `handle` kartı açar (satır 125).

## 3. Mutlaka bilmen gereken yerler

| Kod | Ne yapıyor | Ders bağlantısı |
| --- | --- | --- |
| [Room.java:96](server/src/Room.java#L96) `flip` | Kontrol + alma aynı `synchronized` blokta. Aynı karta iki kişi dokunursa ikincisi kartı `HELD` bulur ve `REJECT` alır. | L2 critical section, L3 "atomic transaction" |
| [Room.java:114](server/src/Room.java#L114) `flipUnsafe` | Sadece deney için: kontrol ve alma iki ayrı kilitte. İki kişi de kartı alabilir. | HW1-B Bug3 (NON_ATOMIC_TRANSACTION) |
| [Room.java:223](server/src/Room.java#L223) `tick` | `RoomTicker` her 100 ms çağırır: yanlış çifti kapatır, tek kartı 3 sn sonra kapatır, süre bitince maçı bitirir. | Monitör metodu, ayrı zamanlayıcı thread |
| [Room.java:274](server/src/Room.java#L274) `checkInvariants` | Maç sonu kontrolü: hiçbir kart iki kez toplanmadı, puan toplamı = toplanan çift. | Safety property |
| [Room.java:315](server/src/Room.java#L315) `nextSeq` | Her olaya sıra numarası. Oda tek sıralayıcı. TCP bağlantı başına FIFO olduğu için herkes olayları aynı sırada görür. | L6 centralized, L10 total ordering |
| [Outbox.java:16](server/src/Outbox.java#L16) `put` | Bounded buffer'a koyar. **Asla beklemez**, çünkü çağıran oda kilidini tutuyor. Doluysa telefon çok yavaştır, atılır. | L3 producer/consumer |
| [Outbox.java:38](server/src/Outbox.java#L38) `take` | `while (boş) wait()`. `if` değil `while`. | L3 Java-style monitor, HW1-B Bug1 |
| [Lobby.java:10](server/src/Lobby.java#L10), [Lobby.java:29](server/src/Lobby.java#L29) | Oda listesi. Kilit sırası hep Lobby → Room. | L4 deadlock prevention (circular wait yok) |
| [ClientHandler.java:120](server/src/ClientHandler.java#L120) `leaveRoom` | Önce `room.leave` (Room kilidi alınıp bırakılır), sonra `lobby.removeIfEmpty` (Lobby → Room). Ters sıra hiç yok. | L4 lock ordering |
| [GameServer.java:28](server/src/GameServer.java#L28) `serve` | `ServerSocket.accept()` döngüsü, her bağlantıya bir thread. | L4-2 TCP sockets |

## 4. Neden doğru? (kısa gerekçeler)

**Bir kartı sadece bir kişi alır.** `checkFlip` ve `takeCard` aynı `synchronized (this)` bloğunda. İki `flip` çağrısı aynı anda olamaz, biri diğerinden sonra çalışır. İlki kartı `HIDDEN` bulur ve `HELD` yapar. İkincisi kartı artık `HELD` bulur ve reddedilir.

**Bir çift iki kez toplanamaz.** Bir kart sadece `HELD` iken toplanabilir ve toplanınca `COLLECTED` olur. `COLLECTED` bir kart bir daha hiç değişmez (`checkFlip` sadece `HIDDEN` kartı kabul eder).

**Puanlar tutarlı.** Her toplama tam 1 puan ekler. STEAL bir puanı bir kişiden alıp diğerine verir, toplam değişmez. Bu yüzden maç sonunda puan toplamı, toplanan çift sayısına eşit olur.

**Deadlock yok.** Kilitler hep aynı sırayla alınır: Lobby → Room → Outbox. Room hiçbir zaman Lobby'yi çağırmaz, Outbox hiçbir zaman Room'u çağırmaz. Döngüsel bekleme oluşamaz. `Outbox.put` hiç beklemediği için oda kilidini tutan thread asla bir telefonu beklemez.

**Herkes aynı grid'i görür.** Olaylar oda kilidi altında üretilir ve her outbox'a aynı sırayla konur. Her bağlantıda TCP sırayı korur. Telefonlar olayları geldikleri sırada uygular.

## 5. Android tarafı (kısa)

| Dosya | Görev |
| --- | --- |
| [Connection.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Connection.kt) | TCP: gönderici thread (kuyruk) + okuyucu thread. Android'de ağ işlemi UI thread'inde yapılamaz. |
| [Game.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt) | Ekran durumu ve `handle`: sunucu olaylarını sırayla uygular, sesleri çalar. Telefon kendi başına karar vermez. |
| [Ui.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Ui.kt) | 4 ekran (Compose). Eşzamanlılıkla ilgisi yok. |
| [Sounds.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Sounds.kt) | Müzik + efektler. Sesler `tools/make_sounds.py` ile bizim tarafımızdan üretildi. |

## 6. Deneyler (kısa)

- [Bot.java](bots/src/Bot.java): sahte telefon. Bir monitör; okuyucu thread günceller, `flipAndWait` (satır 165) cevap gelene kadar bekler.
- [Barrier.java](bots/src/Barrier.java): E2'de 4 botun aynı anda dokunması için yazdığımız monitör.
- [Experiments.java](bots/src/Experiments.java): E1 (satır 114), E2 (182), E4 (239), E5 (305). Sunucu ve botlar aynı programda, boş bir portta çalışır.
- Hepsini çalıştırmak: `./experiments/run_all.sh` (yaklaşık 7 dakika).

## 7. Demoda gelebilecek sorular

**İki kişi aynı anda dokunursa kim kazanır?**
Sunucuya önce ulaşanın isteği kilidi önce alır. Dağıtık sistemde ortak bir saat olmadığı için "gerçekte kim önce dokundu" bilinemez (L5-2); sunucuya varış sırası tek adil ölçü.

**Neden tek oda kilidi? Kart başına kilit daha hızlı olmaz mı?**
Bir hamle birden fazla şeyi değiştirir: kart, oyuncunun elindeki kartlar, puan ve ultiler (FREEZE/STEAL başka oyuncuyu etkiler). Kart başına kilit birden çok kilit demek, bu da kilit sırası ve deadlock riski demek. Oda başına tek kilit basit ve deadlock'suz. Farklı odalar zaten paralel çalışır. E4 bu tasarımın 400 botta bile yettiğini gösteriyor.

**`Outbox.put` neden beklemiyor? Derste bounded buffer'da producer bekliyordu.**
Producer burada oda; oda kilidini tutarken beklerse yavaş bir telefon bütün odayı durdurur. Bu yüzden kuyruk dolarsa o telefonu atıyoruz. E5 bunu ölçüyor.

**Neden `if` değil `while`?**
Java monitörlerinde uyandırılan thread kilidi tekrar alana kadar durum değişebilir (Java-style monitor, L3). HW1-B Bug1 tam olarak buydu.

**Deadlock olabilir mi?**
Hayır: tek yönlü kilit sırası (Lobby → Room → Outbox) ve kilit tutarken hiç beklenmiyor. Circular wait koşulu sağlanamaz (L4).

**`--unsafe` ne?**
Sadece deney için. Kontrol ve alma iki ayrı `synchronized` blokta. E2/E3 bu durumda aynı kartı birden çok oyuncunun alabildiğini gösteriyor.

**Telefon neden kendi başına kartı açmıyor?**
Sunucu otoriter olsun diye. Kapalı kartların sembolleri telefona hiç gönderilmiyor (PEEK hariç), hile yapılamaz ve herkes aynı durumu görür.

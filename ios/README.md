# Polka for iPhone and iPad

The page is the same as on Android (`../assets`, not a copy). Everything the page cannot do itself is written anew in Swift, without third-party libraries.

- `Core/` talks to DSM and knows nothing of the screen: sessions, certificates, transfers, previews. Tested on its own by `test_core.py`.
- `App/` is the iPhone part: the page with its own address `polka://app/`, the bridge, the Keychain, the windows of iOS.
- `Polka.xcodeproj` needs Xcode 16 or newer. The app needs iOS 16 or newer. The whole screen of iPhone Duo and its fold (`App/Fold.swift`) need Xcode 27.1 or newer; an older one builds the same app without them.
- `run_sim.py` runs the app in a simulator against the pretend NAS of `../test/mock_dsm.py`. GitHub does it on every change of the branch `ios`.

What there is so far: signing in, the NAS page, files with looking, downloading and passing on, films.

## Установка на свой iPhone с Mac

Нужны Mac с Xcode 16 или новее, iPhone с iOS 16 или новее, кабель и обычный Apple ID. Платный аккаунт не нужен. На iPad всё так же. Для iPhone Duo нужен Xcode 27.1 или новее: собранное в более старом iOS покажет не во весь экран и без режима раскладушки.

1. Скачайте ветку: `git clone -b ios https://github.com/yuraky58/polka.git`, затем откройте `polka/ios/Polka.xcodeproj`.
2. Xcode, Settings, Accounts: войдите в свой Apple ID. Больше нигде его вводить не нужно.
3. Слева выберите проект Polka, затем цель Polka, вкладка Signing & Capabilities. В Team укажите своё имя с пометкой Personal Team. Если Xcode скажет, что идентификатор занят, допишите к `ru.polka.ios` что-нибудь своё.
4. Подключите iPhone, разблокируйте его и согласитесь доверять компьютеру. На iPhone включите Настройки, Конфиденциальность и безопасность, Режим разработчика. Телефон перезагрузится.
5. Вверху в Xcode выберите свой iPhone и нажмите Run (треугольник).
6. При первом запуске iPhone попросит доверять разработчику: Настройки, Основные, VPN и управление устройством, ваш Apple ID, Доверять.
7. Когда Polka спросит про локальную сеть, разрешите. Иначе iOS не пустит её к NAS дома.

С бесплатной подписью приложение работает 7 дней. Потом снова нажмите Run: вход и настройки сохранятся. Удалять приложение перед этим не нужно, вместе с ним уйдут и скачанные файлы.

Скачанное лежит в приложении «Файлы», раздел «На iPhone», папка Polka.
В резервную копию iPhone ничего из Polka не попадает: ни пароли, ни скачанное. После переноса на новый телефон войдите заново.

## TestFlight: сборка на серверах Apple, без кабеля

Нужны платный Apple Developer Program и один раз Mac с Xcode. Ключей подписи на GitHub не будет: подписывает Apple.

1. В Xcode, Settings, Accounts войдите в Apple ID с платным аккаунтом. Откройте `ios/Polka.xcodeproj`, вкладка Signing & Capabilities: оставьте «Automatically manage signing» и выберите в Team свой платный аккаунт. Идентификатор `ru.polka.ios` не меняйте.
2. Слева откройте Report navigator, кнопка Cloud, Get Started. Выберите Polka.
3. В окне Review Workflow нажмите Edit Workflow:
   - Start Conditions: уберите Branch Changes, добавьте Tag Changes для меток, которые начинаются с `ios-`. Иначе каждая правка тратила бы часы сборки.
   - Environment: Xcode 27.1 или новее, иначе не будет режима раскладушки.
   - Actions: Archive, iOS.
   - Post-Actions: TestFlight Internal Testing. Группу тестеров можно добавить и позже.
4. Нажмите Grant Access и дайте Xcode Cloud доступ к одному репозиторию `polka`. Он откроет GitHub.
5. Xcode предложит создать запись приложения в App Store Connect: согласитесь. Имя в App Store должно быть свободным, на телефоне всё равно будет Polka.
6. Start Build, ветка `ios`. Письмо придёт, когда сборка готова.
7. На [appstoreconnect.apple.com](https://appstoreconnect.apple.com) откройте Polka, TestFlight, добавьте себя во внутреннюю группу. На iPhone или iPad поставьте приложение TestFlight и примите приглашение.

Внутренних тестеров бывает до 100. Посторонним Apple сначала проверяет первую сборку. Сборка живёт 90 дней.

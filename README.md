# T Phone Navigation 1.3.2

Přehled aplikací vlevo, Domů uprostřed, Zpět vpravo. Klepací tlačítka se zobrazují na výšku přes službu přístupnosti. Aplikace sama nemění navigaci Androidu. Root není potřeba.

## Původní místo pro ikony na T Phone 2 Pro

V **Navigaci systému** vyber **Navigace třemi tlačítky**. Android tak sám vyhradí spodní pás a Quickstep může umístit oblíbené aplikace nad něj. V nabídce smějí ikony při posunu prosvítat za lištou. Služba vykreslí tlačítka do změřeného spodního pásu a zachytává v něm dotyky. Výchozí středy leží na 25 %, 50 % a 75 % šířky. Na šířku, při zamčení a při vypnutí služby zůstává původní ovládání Androidu.

Volba **Barvy T Phone** je určená pro oranžovou tapetu a světlou nabídku aplikací Quickstepu. Na ploše a v nabídce zůstává vidět systémové pozadí i prostřední symbol. Pouze dvě původní krajní značky překryjí malé plochy v barvě daného zobrazení. Aplikace sama nemění SystemUI. Při jiném motivu, při přechodu mezi obrazovkami nebo pokud Quickstep neoznámí změnu nabídky mohou být tyto plochy viditelné. Při odemčení se mohou krátce ukázat původní tlačítka. V ostatních aplikacích je lišta jednobarevná podle světlého či tmavého režimu. Vypnutím volby dostaneš jednobarevnou lištu všude.

V režimu gest Android pro trojici tlačítek nevyhradí stejný prostor. Přidaná tlačítka pak mohou překrývat ikony aplikací. Výška tlačítek a tmavý obrys se nastavují pouze u gest. Čárku zobrazuje Android.

## Probuzení a restart

Po volbě **Ponechat lištu** si aplikace zapamatuje zapnutí, rozestup i vibrace. Při zhasnutí displeje nechá okno připravené. Dokud je telefon zamčený, lišta je průhledná a nepřijímá dotyky. Po odemčení aplikace znovu použije stejné okno, pokud se nezměnily rozměry lišty.

Po vypnutí a zapnutí telefonu se lišta obnoví při prvním odemčení, jakmile Android znovu připojí povolenou službu přístupnosti. Aplikaci nemusíš otevírat.

Po podržení Domů nebo volbě **Vypnout lištu** zůstane panel vypnutý. Nepotvrzená zkouška se po restartu neobnovuje. Aplikace sama nezapíná oprávnění přístupnosti. Pokud je telefon odebere, je nutné službu povolit v nastavení Androidu.

## Rozestup tlačítek

Výchozí rozestup vychází z poměru naměřeného na T Phone 2 Pro a přizpůsobí se šířce displeje. Domů zůstává uprostřed. Obě krajní ikony i jejich dotykové plochy se posouvají společně. Posuvníkem doleva je přiblížíš ke středu, doprava je od sebe oddálíš. Tlačítka − a + mění rozestup po malých krocích. Změnu vidíš hned i na zapnuté liště. Rozestup se uloží automaticky. Tlačítko **Výchozí** vrátí základní rozestup.

## Vibrace tlačítek

Při dotyku kteréhokoli ze tří tlačítek aplikace požádá Android o běžnou hmatovou odezvu virtuální klávesy. Přepínač **Vibrace tlačítek** je ve výchozím stavu zapnutý. Změny platí ihned a zůstanou uložené. Aby byla odezva cítit, musí být povolená i v systémovém nastavení dotykové odezvy.

## Použití

1. V části Actions vyber úspěšný běh a stáhni artefakt TPhoneNavigation. Rozbal ZIP a nainstaluj APK.
2. Spusť T Phone Navigation, zvol v Navigaci systému tři tlačítka, otevři Přístupnost a povol službu T Phone Navigation.
3. Vrať se do aplikace a klepni na **Vyzkoušet na 30 s**. Zkontroluj, že dole vidíš jednu řadu tlačítek a že fungují. V aplikaci zvol **Ponechat lištu**, jinak se zkouška po 30 sekundách ukončí.
4. Podržením prostředního tlačítka na nové liště ji vypneš. Pak telefon ovládáš tak, jak sis nastavil v Androidu. Můžeš také použít **Vypnout lištu** nebo vypnout službu v Přístupnosti.

Při aktivní liště se třemi tlačítky a zapnuté volbě Barvy T Phone služba odebírá události změny stavu okna. Rozlišuje balíček aplikace a u podporovaných launcherů krátký popis zobrazení. Tyto údaje neukládá. Nevyžaduje přístup ke stromu oken, pořizování snímků ani internet. Používá tři globální navigační akce po klepnutí. Na šířku a při uzamčení se panel skryje. Překrytí může záviset na výrobci a verzi systému. Může překrýt další tlačítka Androidu včetně přepínače klávesnic. Při problémech podrž Domů a v Navigaci systému případně znovu zvol tři tlačítka.

## Sestavení a kontrola

JDK 17, Gradle 8.9, Android SDK 35. Příkaz `gradle :app:assembleDebug` vytvoří testovací APK. GitHub Actions ověřuje podpis a testuje navigaci na samostatném emulátoru Androidu 15. Testovací podpis se na novém stroji může změnit, takže starší instalaci s jiným podpisem bude nutné před aktualizací odinstalovat.

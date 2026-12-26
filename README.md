# T Phone Navigation 1.2.3

Zpět vpravo, Domů uprostřed, Přehled aplikací vlevo. Testovací Android aplikace pro třítlačítkovou navigaci na výšku. Vytváří vlastní panel v místě systémové lišty přes službu přístupnosti. Systémové nastavení nemění a nepotřebuje root.

## Probuzení a restart

Po volbě **Ponechat lištu** si aplikace zapamatuje zapnutí, rozestup i vibrace. Při zhasnutí displeje nechá okno připravené. Dokud je telefon zamčený, lišta je průhledná a nepřijímá dotyky. Jakmile Android po odemčení na výšku zpřístupní tři systémová tlačítka, aplikace může znovu zobrazit stejné okno. Tím se zkrátí přepnutí mezi lištami. Během odemykání může být na některých telefonech krátce vidět systémová lišta.

Po vypnutí a zapnutí telefonu se lišta obnoví při prvním odemčení, jakmile Android znovu připojí povolenou službu přístupnosti. Aplikaci nemusíš otevírat.

Po podržení Domů nebo volbě **Vrátit původní tlačítka** zůstane panel vypnutý. Nepotvrzená zkouška se po restartu neobnovuje. Aplikace sama nezapíná oprávnění přístupnosti. Pokud je telefon odebere, je nutné službu povolit v nastavení Androidu.

## Rozestup tlačítek

Výchozí rozestup vychází z poměru naměřeného na emulátoru Androidu 15 a přizpůsobí se šířce displeje. Domů zůstává uprostřed. Obě krajní ikony i jejich dotykové plochy se posouvají společně. Posuvníkem doleva je přiblížíš ke středu, doprava je od sebe oddálíš. Tlačítka − a + mění rozestup po malých krocích. Změnu vidíš hned i na zapnuté liště. Rozestup se uloží automaticky. Tlačítko **Výchozí** vrátí základní rozestup.

## Vibrace tlačítek

Při dotyku kteréhokoli ze tří tlačítek aplikace požádá Android o běžnou hmatovou odezvu virtuální klávesy. Přepínač **Vibrace tlačítek** je ve výchozím stavu zapnutý. Změny platí ihned a zůstanou uložené. Aby byla odezva cítit, musí být povolená i v systémovém nastavení dotykové odezvy.

## Použití

1. V části Actions vyber úspěšný běh a stáhni artefakt TPhoneNavigation. Rozbal ZIP a nainstaluj APK.
2. V telefonu ponech navigaci třemi tlačítky. Spusť T Phone Navigation, otevři Přístupnost a povol službu T Phone Navigation.
3. Vrať se do aplikace a klepni na **Vyzkoušet na 30 s**. Zkontroluj, že dole vidíš jednu řadu tlačítek a že fungují. V aplikaci zvol **Ponechat lištu**, jinak se po 30 sekundách vrátí původní tlačítka.
4. Podržením prostředního tlačítka na nové liště ji vypneš. Můžeš také použít **Vrátit původní tlačítka** nebo vypnout službu v Přístupnosti.

Služba nevyžaduje čtení obsahu oken, snímky obrazovky, odběr událostí přístupnosti ani přístup k síti. Používá tři globální navigační akce po klepnutí. Na šířku a při uzamčení se panel skryje. Překrytí může záviset na výrobci a verzi systému. Může překrýt další tlačítka Androidu včetně přepínače klávesnic. Při problémech podrž Domů a vrať se k původním tlačítkům.

## Sestavení a kontrola

JDK 17, Gradle 8.9, Android SDK 35. Příkaz `gradle :app:assembleDebug` vytvoří testovací APK. GitHub Actions ověřuje podpis a testuje navigaci na samostatném emulátoru Androidu 15. Testovací podpis se na novém stroji může změnit, takže starší instalaci s jiným podpisem bude nutné před aktualizací odinstalovat.

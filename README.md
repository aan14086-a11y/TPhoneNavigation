# T Phone Navigation 1.3.1

Přehled aplikací vlevo, Domů uprostřed, Zpět vpravo. Klepací tlačítka se zobrazují na výšku přes službu přístupnosti. Aplikace sama nemění navigaci Androidu. Root není potřeba.

## Průhledné pozadí a odemykání

Pro zobrazení tapety pod tlačítky otevři v aplikaci **Navigace systému** a vyber **Navigace gesty**. Pokud se otevře hlavní nastavení, vyhledej v něm „Navigace systému“. Přepni se zpět do aplikace a zapni lištu. Tlačítka ovládáš klepnutím jako dřív. Android už při odemčení nevykresluje trojici v opačném pořadí. Vlastní tlačítka se objeví po odemčení, krátce tedy může být vidět jen tenká systémová čárka. Na ploše je pod ikonami přímo tapeta, v aplikacích jejich vlastní pozadí.

V režimu gest na Androidu 15 je celá řada s tlačítky ve výchozí poloze nad oblastí vyhrazenou pro gesta. Aplikace odešle povel rovnou po klepnutí, vibrace proběhne už při dotyku. Klepnutí mezi ikonami prochází do aplikace pod nimi. Přímo pod ikonami se ovládací prvky mohou překrývat. Posuvníkem **Výška tlačítek** můžeš řadu posunout. Příliš nízká poloha může rušit přechod domů nebo přehled aplikací. Tlačítko **Výchozí** vedle posuvníku vrací doporučenou výšku.

Přepínač **Tmavý obrys ikon** vypíná pouze tenkou konturu. Na světlé ploše ji doporučujeme ponechat zapnutou. V režimu gest aplikace nekreslí žádnou plochu za ikonami. Čárku pod tlačítky vykresluje Android. Aplikace sama nevypíná žádné systémové funkce.

Pokud tlačítka na tvém telefonu nefungují spolehlivě, zvol v Navigaci systému znovu tři tlačítka. Tehdy malá tmavá pole překryjí původní ikony, okolí zůstane průhledné. Při odemčení můžeš v tomto režimu krátce zahlédnout původní pořadí.

## Probuzení a restart

Po volbě **Ponechat lištu** si aplikace zapamatuje zapnutí, rozestup i vibrace. Při zhasnutí displeje nechá okno připravené. Dokud je telefon zamčený, lišta je průhledná a nepřijímá dotyky. Po odemčení aplikace znovu použije stejné okno, pokud se nezměnily rozměry lišty.

Po vypnutí a zapnutí telefonu se lišta obnoví při prvním odemčení, jakmile Android znovu připojí povolenou službu přístupnosti. Aplikaci nemusíš otevírat.

Po podržení Domů nebo volbě **Vypnout lištu** zůstane panel vypnutý. Nepotvrzená zkouška se po restartu neobnovuje. Aplikace sama nezapíná oprávnění přístupnosti. Pokud je telefon odebere, je nutné službu povolit v nastavení Androidu.

## Rozestup tlačítek

Výchozí rozestup vychází z poměru naměřeného na emulátoru Androidu 15 a přizpůsobí se šířce displeje. Domů zůstává uprostřed. Obě krajní ikony i jejich dotykové plochy se posouvají společně. Posuvníkem doleva je přiblížíš ke středu, doprava je od sebe oddálíš. Tlačítka − a + mění rozestup po malých krocích. Změnu vidíš hned i na zapnuté liště. Rozestup se uloží automaticky. Tlačítko **Výchozí** vrátí základní rozestup.

## Vibrace tlačítek

Při dotyku kteréhokoli ze tří tlačítek aplikace požádá Android o běžnou hmatovou odezvu virtuální klávesy. Přepínač **Vibrace tlačítek** je ve výchozím stavu zapnutý. Změny platí ihned a zůstanou uložené. Aby byla odezva cítit, musí být povolená i v systémovém nastavení dotykové odezvy.

## Použití

1. V části Actions vyber úspěšný běh a stáhni artefakt TPhoneNavigation. Rozbal ZIP a nainstaluj APK.
2. Spusť T Phone Navigation, vyber režim navigace, otevři Přístupnost a povol službu T Phone Navigation.
3. Vrať se do aplikace a klepni na **Vyzkoušet na 30 s**. Zkontroluj, že dole vidíš jednu řadu tlačítek a že fungují. V aplikaci zvol **Ponechat lištu**, jinak se zkouška po 30 sekundách ukončí.
4. Podržením prostředního tlačítka na nové liště ji vypneš. Pak telefon ovládáš tak, jak sis nastavil v Androidu. Můžeš také použít **Vypnout lištu** nebo vypnout službu v Přístupnosti.

Služba nevyžaduje čtení obsahu oken, snímky obrazovky, odběr událostí přístupnosti ani přístup k síti. Používá tři globální navigační akce po klepnutí. Na šířku a při uzamčení se panel skryje. Překrytí může záviset na výrobci a verzi systému. Může překrýt další tlačítka Androidu včetně přepínače klávesnic. Při problémech podrž Domů a v Navigaci systému případně znovu zvol tři tlačítka.

## Sestavení a kontrola

JDK 17, Gradle 8.9, Android SDK 35. Příkaz `gradle :app:assembleDebug` vytvoří testovací APK. GitHub Actions ověřuje podpis a testuje navigaci na samostatném emulátoru Androidu 15. Testovací podpis se na novém stroji může změnit, takže starší instalaci s jiným podpisem bude nutné před aktualizací odinstalovat.

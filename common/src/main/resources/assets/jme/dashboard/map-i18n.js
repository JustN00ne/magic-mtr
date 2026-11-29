/* MAGIC web map texts in every language the map offers (English, French, Dutch, Portuguese, Polish, Czech, Russian,
   Chinese, Korean, Japanese, Spanish). Missing texts fall back to English. */
(function(global){
'use strict';

var LANGS = [
  ['en', 'English'], ['fr', 'Français'], ['nl', 'Nederlands'], ['pt-PT', 'Português (Portugal)'], ['pl', 'Polski'],
  ['cs', 'Čeština'], ['ru', 'Русский'], ['zh', '中文（简体）'], ['ko', '한국어'], ['ja', '日本語'], ['es', 'Español']
];
var I18N = {
  en: {
    connecting: 'connecting…', live: 'Live', offline: 'No connection',
    trains: { one: '{n} train', other: '{n} trains' }, late: { other: '{n} delayed' },
    allLines: 'All lines', mapStyle: 'Map style', liveLines: 'Live lines', theme: 'Light/dark theme', openDashboard: 'Open dashboard', language: 'Language',
    onTime: 'On time', early: '{n} min early', earlyLegend: 'Early', canceled: 'Cancelled', outOfService: 'Out of service',
    toFirstStop: 'On its way to the first stop or the depot', noStops: 'No known stops.', next: 'Next', nextStop: 'Next: {name}', nextStopTitle: 'Next stop',
    noTrains: 'No trains right now.', status: 'Status', speed: 'Speed', route: 'Stops', follow: 'Follow train', following: 'Following train',
    viewLine: 'View line', close: 'Close', headingHere: 'Heading to this station', trainsCol: 'Trains', delayedCol: 'Delayed', stopsCol: 'Stops',
    inService: 'Trains in service', stopsTitle: 'Stops',
    vehiclesOff: 'Trains are turned off on the server. Turn on "Show Vehicles" for the system map in the MAGIC settings.'
  },
  fr: {
    connecting: 'connexion…', live: 'En direct', offline: 'Pas de connexion',
    trains: { one: '{n} train', other: '{n} trains' }, late: { other: '{n} en retard' },
    allLines: 'Toutes les lignes', mapStyle: 'Style de carte', liveLines: 'Lignes en direct', theme: 'Thème clair/sombre', openDashboard: 'Ouvrir le tableau de bord', language: 'Langue',
    onTime: "À l'heure", early: "{n} min d'avance", earlyLegend: 'En avance', canceled: 'Supprimé', outOfService: 'Hors service',
    toFirstStop: 'En route vers son premier arrêt ou le dépôt', noStops: 'Aucun arrêt connu.', next: 'Prochain', nextStop: 'Prochain arrêt : {name}', nextStopTitle: 'Prochain arrêt',
    noTrains: 'Aucun train pour le moment.', status: 'État', speed: 'Vitesse', route: 'Parcours', follow: 'Suivre le train', following: 'Train suivi',
    viewLine: 'Voir la ligne', close: 'Fermer', headingHere: 'En route vers cette gare', trainsCol: 'Trains', delayedCol: 'En retard', stopsCol: 'Arrêts',
    inService: 'Trains en service', stopsTitle: 'Arrêts',
    vehiclesOff: 'Les trains sont désactivés sur le serveur. Activez « Show Vehicles » pour le plan du réseau dans les réglages de MAGIC.'
  },
  nl: {
    connecting: 'verbinden…', live: 'Live', offline: 'Geen verbinding',
    trains: { one: '{n} trein', other: '{n} treinen' }, late: { other: '{n} vertraagd' },
    allLines: 'Alle lijnen', mapStyle: 'Kaartstijl', liveLines: 'Live lijnen', theme: 'Licht/donker thema', openDashboard: 'Dashboard openen', language: 'Taal',
    onTime: 'Op tijd', early: '{n} min te vroeg', earlyLegend: 'Te vroeg', canceled: 'Rijdt niet', outOfService: 'Buiten dienst',
    toFirstStop: 'Onderweg naar de eerste halte of het depot', noStops: 'Geen haltes bekend.', next: 'Volgende', nextStop: 'Volgende: {name}', nextStopTitle: 'Volgende halte',
    noTrains: 'Op dit moment geen treinen.', status: 'Status', speed: 'Snelheid', route: 'Haltes', follow: 'Trein volgen', following: 'Trein wordt gevolgd',
    viewLine: 'Lijn bekijken', close: 'Sluiten', headingHere: 'Onderweg naar dit station', trainsCol: 'Treinen', delayedCol: 'Vertraagd', stopsCol: 'Haltes',
    inService: 'Treinen in dienst', stopsTitle: 'Haltes',
    vehiclesOff: 'Treinen staan uit op de server. Zet "Show Vehicles" voor de netkaart aan in de MAGIC-instellingen.'
  },
  'pt-PT': {
    connecting: 'a ligar…', live: 'Ao vivo', offline: 'Sem ligação',
    trains: { one: '{n} comboio', other: '{n} comboios' }, late: { other: '{n} com atraso' },
    allLines: 'Todas as linhas', mapStyle: 'Estilo do mapa', liveLines: 'Linhas ao vivo', theme: 'Tema claro/escuro', openDashboard: 'Abrir o painel', language: 'Idioma',
    onTime: 'Pontual', early: '{n} min adiantado', earlyLegend: 'Adiantado', canceled: 'Suprimido', outOfService: 'Fora de serviço',
    toFirstStop: 'A caminho da primeira paragem ou do depósito', noStops: 'Sem paragens conhecidas.', next: 'Próxima', nextStop: 'Próxima: {name}', nextStopTitle: 'Próxima paragem',
    noTrains: 'Nenhum comboio de momento.', status: 'Estado', speed: 'Velocidade', route: 'Percurso', follow: 'Seguir comboio', following: 'A seguir o comboio',
    viewLine: 'Ver linha', close: 'Fechar', headingHere: 'A caminho desta estação', trainsCol: 'Comboios', delayedCol: 'Com atraso', stopsCol: 'Paragens',
    inService: 'Comboios em serviço', stopsTitle: 'Paragens',
    vehiclesOff: 'Os comboios estão desativados no servidor. Ative "Show Vehicles" do mapa do sistema nas definições do MAGIC.'
  },
  pl: {
    connecting: 'łączenie…', live: 'Na żywo', offline: 'Brak połączenia',
    trains: { one: '{n} pociąg', few: '{n} pociągi', many: '{n} pociągów', other: '{n} pociągu' },
    late: { one: '{n} opóźniony', few: '{n} opóźnione', many: '{n} opóźnionych', other: '{n} opóźnionego' },
    allLines: 'Wszystkie linie', mapStyle: 'Styl mapy', liveLines: 'Linie na żywo', theme: 'Motyw jasny/ciemny', openDashboard: 'Otwórz panel', language: 'Język',
    onTime: 'Punktualnie', early: '{n} min przed czasem', earlyLegend: 'Przed czasem', canceled: 'Odwołany', outOfService: 'Poza kursem',
    toFirstStop: 'W drodze do pierwszego przystanku lub zajezdni', noStops: 'Brak znanych przystanków.', next: 'Następny', nextStop: 'Następny: {name}', nextStopTitle: 'Następny przystanek',
    noTrains: 'Obecnie brak pociągów.', status: 'Status', speed: 'Prędkość', route: 'Trasa', follow: 'Śledź pociąg', following: 'Śledzenie pociągu',
    viewLine: 'Pokaż linię', close: 'Zamknij', headingHere: 'W drodze do tej stacji', trainsCol: 'Pociągi', delayedCol: 'Opóźnione', stopsCol: 'Przystanki',
    inService: 'Pociągi w kursie', stopsTitle: 'Przystanki',
    vehiclesOff: 'Pociągi są wyłączone na serwerze. Włącz „Show Vehicles” dla mapy systemu w ustawieniach MAGIC.'
  },
  cs: {
    connecting: 'připojování…', live: 'Živě', offline: 'Bez připojení',
    trains: { one: '{n} vlak', few: '{n} vlaky', many: '{n} vlaku', other: '{n} vlaků' },
    late: { one: '{n} zpožděný', few: '{n} zpožděné', many: '{n} zpožděného', other: '{n} zpožděných' },
    allLines: 'Všechny linky', mapStyle: 'Styl mapy', liveLines: 'Linky živě', theme: 'Světlý/tmavý motiv', openDashboard: 'Otevřít panel', language: 'Jazyk',
    onTime: 'Včas', early: '{n} min napřed', earlyLegend: 'Napřed', canceled: 'Zrušen', outOfService: 'Mimo provoz',
    toFirstStop: 'Na cestě do první zastávky nebo do depa', noStops: 'Žádné známé zastávky.', next: 'Další', nextStop: 'Další: {name}', nextStopTitle: 'Další zastávka',
    noTrains: 'Momentálně žádné vlaky.', status: 'Stav', speed: 'Rychlost', route: 'Trasa', follow: 'Sledovat vlak', following: 'Sleduji vlak',
    viewLine: 'Zobrazit linku', close: 'Zavřít', headingHere: 'Na cestě do této stanice', trainsCol: 'Vlaky', delayedCol: 'Zpožděné', stopsCol: 'Zastávky',
    inService: 'Vlaky v provozu', stopsTitle: 'Zastávky',
    vehiclesOff: 'Vlaky jsou na serveru vypnuté. Zapněte „Show Vehicles“ pro mapu sítě v nastavení MAGIC.'
  },
  ru: {
    connecting: 'подключение…', live: 'Онлайн', offline: 'Нет связи',
    trains: { one: '{n} поезд', few: '{n} поезда', many: '{n} поездов', other: '{n} поезда' },
    late: { one: '{n} опаздывает', other: '{n} опаздывают' },
    allLines: 'Все линии', mapStyle: 'Стиль карты', liveLines: 'Линии онлайн', theme: 'Светлая/тёмная тема', openDashboard: 'Открыть панель', language: 'Язык',
    onTime: 'По расписанию', early: 'Раньше на {n} мин', earlyLegend: 'Раньше графика', canceled: 'Отменён', outOfService: 'Не в рейсе',
    toFirstStop: 'Следует к первой остановке или в депо', noStops: 'Остановки неизвестны.', next: 'Следующая', nextStop: 'Следующая: {name}', nextStopTitle: 'Следующая остановка',
    noTrains: 'Сейчас поездов нет.', status: 'Статус', speed: 'Скорость', route: 'Остановки', follow: 'Следить за поездом', following: 'Слежение за поездом',
    viewLine: 'Показать линию', close: 'Закрыть', headingHere: 'Следуют к этой станции', trainsCol: 'Поезда', delayedCol: 'Опаздывают', stopsCol: 'Остановки',
    inService: 'Поезда на линии', stopsTitle: 'Остановки',
    vehiclesOff: 'Поезда отключены на сервере. Включите «Show Vehicles» для схемы сети в настройках MAGIC.'
  },
  zh: {
    connecting: '连接中…', live: '实时', offline: '无连接',
    trains: { other: '{n} 列列车' }, late: { other: '{n} 列晚点' },
    allLines: '全部线路', mapStyle: '地图样式', liveLines: '实时线路', theme: '浅色/深色主题', openDashboard: '打开控制面板', language: '语言',
    onTime: '准点', early: '提前 {n} 分钟', earlyLegend: '提前', canceled: '已取消', outOfService: '非运营',
    toFirstStop: '正驶往首站或车辆段', noStops: '暂无已知车站。', next: '下一站', nextStop: '下一站：{name}', nextStopTitle: '下一站',
    noTrains: '目前没有列车。', status: '状态', speed: '速度', route: '停靠站', follow: '跟随列车', following: '正在跟随列车',
    viewLine: '查看线路', close: '关闭', headingHere: '驶往本站的列车', trainsCol: '列车', delayedCol: '晚点', stopsCol: '车站',
    inService: '运营中的列车', stopsTitle: '车站',
    vehiclesOff: '服务器已关闭列车显示。请在 MAGIC 设置中为系统地图开启“Show Vehicles”。'
  },
  ko: {
    connecting: '연결 중…', live: '실시간', offline: '연결 없음',
    trains: { other: '열차 {n}대' }, late: { other: '지연 {n}대' },
    allLines: '전체 노선', mapStyle: '지도 스타일', liveLines: '실시간 노선', theme: '라이트/다크 테마', openDashboard: '대시보드 열기', language: '언어',
    onTime: '정시', early: '{n}분 일찍', earlyLegend: '일찍 도착', canceled: '운행 취소', outOfService: '회송',
    toFirstStop: '첫 정차역 또는 차량기지로 가는 중', noStops: '알려진 정차역이 없습니다.', next: '다음', nextStop: '다음: {name}', nextStopTitle: '다음 역',
    noTrains: '현재 운행 중인 열차가 없습니다.', status: '상태', speed: '속도', route: '정차역', follow: '열차 따라가기', following: '열차 따라가는 중',
    viewLine: '노선 보기', close: '닫기', headingHere: '이 역으로 오는 열차', trainsCol: '열차', delayedCol: '지연', stopsCol: '정차역',
    inService: '운행 중인 열차', stopsTitle: '정차역',
    vehiclesOff: '서버에서 열차 표시가 꺼져 있습니다. MAGIC 설정에서 시스템 지도의 "Show Vehicles"를 켜세요.'
  },
  ja: {
    connecting: '接続中…', live: 'ライブ', offline: '接続なし',
    trains: { other: '列車 {n} 本' }, late: { other: '遅延 {n} 本' },
    allLines: 'すべての路線', mapStyle: '地図スタイル', liveLines: 'ライブ路線', theme: 'ライト/ダークテーマ', openDashboard: 'ダッシュボードを開く', language: '言語',
    onTime: '定刻', early: '{n}分早着', earlyLegend: '早着', canceled: '運休', outOfService: '回送',
    toFirstStop: '始発駅または車両基地へ移動中', noStops: '停車駅の情報がありません。', next: '次', nextStop: '次は {name}', nextStopTitle: '次の停車駅',
    noTrains: '現在運行中の列車はありません。', status: '状況', speed: '速度', route: '停車駅', follow: '列車を追跡', following: '列車を追跡中',
    viewLine: '路線を表示', close: '閉じる', headingHere: 'この駅に向かう列車', trainsCol: '列車', delayedCol: '遅延', stopsCol: '停車駅',
    inService: '運行中の列車', stopsTitle: '停車駅',
    vehiclesOff: 'サーバーで列車の表示がオフになっています。MAGIC の設定でシステムマップの「Show Vehicles」をオンにしてください。'
  },
  es: {
    connecting: 'conectando…', live: 'En directo', offline: 'Sin conexión',
    trains: { one: '{n} tren', other: '{n} trenes' }, late: { other: '{n} con retraso' },
    allLines: 'Todas las líneas', mapStyle: 'Estilo del mapa', liveLines: 'Líneas en directo', theme: 'Tema claro/oscuro', openDashboard: 'Abrir el panel', language: 'Idioma',
    onTime: 'Puntual', early: '{n} min adelantado', earlyLegend: 'Adelantado', canceled: 'Cancelado', outOfService: 'Fuera de servicio',
    toFirstStop: 'De camino a su primera parada o a la cochera', noStops: 'No hay paradas conocidas.', next: 'Próxima', nextStop: 'Próxima: {name}', nextStopTitle: 'Próxima parada',
    noTrains: 'No hay trenes en este momento.', status: 'Estado', speed: 'Velocidad', route: 'Recorrido', follow: 'Seguir el tren', following: 'Siguiendo el tren',
    viewLine: 'Ver línea', close: 'Cerrar', headingHere: 'De camino a esta estación', trainsCol: 'Trenes', delayedCol: 'Con retraso', stopsCol: 'Paradas',
    inService: 'Trenes en servicio', stopsTitle: 'Paradas',
    vehiclesOff: 'Los trenes están desactivados en el servidor. Activa «Show Vehicles» del mapa del sistema en los ajustes de MAGIC.'
  }
};


/* Texts added with JN's design. */
var I18N_EXTRA = {
  en: { searchPlaceholder: 'Search for anything', tabStations: 'Stations', tabDelays: 'Delays', tabRoutes: 'Routes',
        routesCount: { one: '{n} route', other: '{n} routes' }, onTimePct: '{p}% on time', back: 'Back', noResults: 'No results',
        onTimeSummary: '{a} of {b} trains on time', worldMap: 'World map', appearance: 'Theme', themeDark: 'Dark', themeLight: 'Light', themeSystem: 'System', speedOnTrains: 'Speed on trains', speedLimit: 'limit {n} km/h' },
  fr: { searchPlaceholder: "Rechercher n'importe quoi", tabStations: 'Gares', tabDelays: 'Retards', tabRoutes: 'Lignes',
        routesCount: { one: '{n} ligne', other: '{n} lignes' }, onTimePct: "{p} % à l'heure", back: 'Retour', noResults: 'Aucun résultat',
        onTimeSummary: "{a} trains sur {b} à l'heure", worldMap: 'Carte du monde', appearance: 'Thème', themeDark: 'Sombre', themeLight: 'Clair', themeSystem: 'Système', speedOnTrains: 'Vitesse sur les trains', speedLimit: 'limite {n} km/h' },
  nl: { searchPlaceholder: 'Zoek naar alles', tabStations: 'Stations', tabDelays: 'Vertragingen', tabRoutes: 'Lijnen',
        routesCount: { one: '{n} lijn', other: '{n} lijnen' }, onTimePct: '{p}% op tijd', back: 'Terug', noResults: 'Geen resultaten',
        onTimeSummary: '{a} van {b} treinen op tijd', worldMap: 'Wereldkaart', appearance: 'Thema', themeDark: 'Donker', themeLight: 'Licht', themeSystem: 'Systeem', speedOnTrains: 'Snelheid bij treinen', speedLimit: 'max. {n} km/u' },
  'pt-PT': { searchPlaceholder: 'Pesquisar qualquer coisa', tabStations: 'Estações', tabDelays: 'Atrasos', tabRoutes: 'Linhas',
        routesCount: { one: '{n} linha', other: '{n} linhas' }, onTimePct: '{p}% pontuais', back: 'Voltar', noResults: 'Sem resultados',
        onTimeSummary: '{a} de {b} comboios pontuais', worldMap: 'Mapa do mundo', appearance: 'Tema', themeDark: 'Escuro', themeLight: 'Claro', themeSystem: 'Sistema', speedOnTrains: 'Velocidade nos comboios', speedLimit: 'limite {n} km/h' },
  pl: { searchPlaceholder: 'Szukaj czegokolwiek', tabStations: 'Stacje', tabDelays: 'Opóźnienia', tabRoutes: 'Linie',
        routesCount: { one: '{n} linia', few: '{n} linie', many: '{n} linii', other: '{n} linii' }, onTimePct: '{p}% punktualnie', back: 'Wstecz', noResults: 'Brak wyników',
        onTimeSummary: '{a} z {b} pociągów punktualnie', worldMap: 'Mapa świata', appearance: 'Motyw', themeDark: 'Ciemny', themeLight: 'Jasny', themeSystem: 'Systemowy', speedOnTrains: 'Prędkość przy pociągach', speedLimit: 'limit {n} km/h' },
  cs: { searchPlaceholder: 'Hledat cokoli', tabStations: 'Stanice', tabDelays: 'Zpoždění', tabRoutes: 'Linky',
        routesCount: { one: '{n} linka', few: '{n} linky', many: '{n} linky', other: '{n} linek' }, onTimePct: '{p} % včas', back: 'Zpět', noResults: 'Žádné výsledky',
        onTimeSummary: '{a} z {b} vlaků včas', worldMap: 'Mapa světa', appearance: 'Motiv', themeDark: 'Tmavý', themeLight: 'Světlý', themeSystem: 'Systém', speedOnTrains: 'Rychlost u vlaků', speedLimit: 'limit {n} km/h' },
  ru: { searchPlaceholder: 'Искать что угодно', tabStations: 'Станции', tabDelays: 'Задержки', tabRoutes: 'Линии',
        routesCount: { one: '{n} линия', few: '{n} линии', many: '{n} линий', other: '{n} линии' }, onTimePct: '{p}% по расписанию', back: 'Назад', noResults: 'Ничего не найдено',
        onTimeSummary: '{a} из {b} поездов по расписанию', worldMap: 'Карта мира', appearance: 'Тема', themeDark: 'Тёмная', themeLight: 'Светлая', themeSystem: 'Системная', speedOnTrains: 'Скорость у поездов', speedLimit: 'огранич. {n} км/ч' },
  zh: { searchPlaceholder: '搜索任何内容', tabStations: '车站', tabDelays: '晚点', tabRoutes: '线路',
        routesCount: { other: '{n} 条线路' }, onTimePct: '准点率 {p}%', back: '返回', noResults: '无结果',
        onTimeSummary: '{b} 列中 {a} 列准点', worldMap: '世界地图', appearance: '主题', themeDark: '深色', themeLight: '浅色', themeSystem: '跟随系统', speedOnTrains: '在列车上显示速度', speedLimit: '限速 {n} km/h' },
  ko: { searchPlaceholder: '무엇이든 검색', tabStations: '역', tabDelays: '지연', tabRoutes: '노선',
        routesCount: { other: '노선 {n}개' }, onTimePct: '정시율 {p}%', back: '뒤로', noResults: '결과 없음',
        onTimeSummary: '열차 {b}대 중 {a}대 정시', worldMap: '월드 지도', appearance: '테마', themeDark: '다크', themeLight: '라이트', themeSystem: '시스템', speedOnTrains: '열차에 속도 표시', speedLimit: '제한 {n} km/h' },
  ja: { searchPlaceholder: '何でも検索', tabStations: '駅', tabDelays: '遅延', tabRoutes: '路線',
        routesCount: { other: '{n} 路線' }, onTimePct: '定時率 {p}%', back: '戻る', noResults: '結果なし',
        onTimeSummary: '{b} 本中 {a} 本が定刻', worldMap: 'ワールドマップ', appearance: 'テーマ', themeDark: 'ダーク', themeLight: 'ライト', themeSystem: 'システム', speedOnTrains: '列車に速度を表示', speedLimit: '制限 {n} km/h' },
  es: { searchPlaceholder: 'Buscar cualquier cosa', tabStations: 'Estaciones', tabDelays: 'Retrasos', tabRoutes: 'Líneas',
        routesCount: { one: '{n} línea', other: '{n} líneas' }, onTimePct: '{p}% puntuales', back: 'Volver', noResults: 'Sin resultados',
        onTimeSummary: '{a} de {b} trenes puntuales', worldMap: 'Mapa del mundo', appearance: 'Tema', themeDark: 'Oscuro', themeLight: 'Claro', themeSystem: 'Sistema', speedOnTrains: 'Velocidad en los trenes', speedLimit: 'límite {n} km/h' }
};
Object.keys(I18N_EXTRA).forEach(function(code){ Object.keys(I18N_EXTRA[code]).forEach(function(k){ I18N[code][k] = I18N_EXTRA[code][k]; }); });

/* Texts of the map (/) itself. Short interface texts in every language; longer help texts fall back to English. */
var I18N_MAP = {
  en: { search: 'Search', searchMap: 'Search stations, lines, trains, railways', legend: 'Legend', layers: 'Map style and layers', show: 'Show',
        layerTrains: 'Trains', layerStations: 'Stations', layerLabels: 'Labels', byService: 'Trains by service', panel: 'Live panel',
        zoomIn: 'Zoom in', zoomOut: 'Zoom out', north: 'Reset north', fitAll: 'Show the whole network', mapConfig: 'Map configuration',
        bgSat: 'Background map saturation', bgSatHint: "The smallest value makes the world map grey, the largest shows Minecraft's colours.",
        bgOpacity: 'Background map opacity', bgOpacityHint: 'How strongly the world map shows under the railways.',
        useServer: "Use the server's settings", configHint: "These settings are saved in this browser only. The server's defaults, and all colours and styles, are in config/MAGIC/config/map-style.yaml. Electrification, gauge and other rail data are in config/MAGIC/system/.",
        station: 'Station', trainLegend: 'Train: line colour, ring = punctuality', legendHint: 'Click an entry to hide or show those rails. Colours are set in map-style.yaml.', gradientHint: 'Colours between the listed values blend smoothly.',
        mapSection: 'Map', kindStation: 'Station', kindLine: 'Line', kindTrain: 'Train', kindRailway: 'Railway',
        pStyle: 'Style', pRailway: 'Railway', pUsage: 'Usage', pMaxSpeed: 'Max speed', pNone: 'none', pOneWay: 'one way', pLength: 'Length', pElectrified: 'Electrified', pVoltage: 'Voltage',
        pGauge: 'Gauge', pOperator: 'Operator', pRef: 'Ref', pSections: 'Sections', pRoutes: 'Routes', pRailId: 'Rail ID', pTo: 'To', pService: 'Service', rail: 'Rail',
        railHint: "Speed, length and shape come from MTR. Add the rail ID to a section's trackIds in config/MAGIC/system/*.json to set its electrification, gauge and more.",
        delayedCount: '{n} delayed' },
  'pt-PT': { search: 'Pesquisar', searchMap: 'Pesquisar estações, linhas, comboios, ferrovias', legend: 'Legenda', layers: 'Estilo do mapa e camadas', show: 'Mostrar',
        layerTrains: 'Comboios', layerStations: 'Estações', layerLabels: 'Nomes', byService: 'Comboios por serviço', panel: 'Painel ao vivo',
        zoomIn: 'Aproximar', zoomOut: 'Afastar', north: 'Repor o norte', fitAll: 'Mostrar a rede toda', mapConfig: 'Configuração do mapa',
        bgSat: 'Saturação do mapa de fundo', bgSatHint: 'O valor mais baixo deixa o mapa do mundo cinzento, o mais alto mostra as cores do Minecraft.',
        bgOpacity: 'Opacidade do mapa de fundo', bgOpacityHint: 'Quão forte o mapa do mundo aparece por baixo das ferrovias.',
        useServer: 'Usar as definições do servidor', configHint: 'Estas definições ficam guardadas só neste browser. As predefinições do servidor, e todas as cores e estilos, estão em config/MAGIC/config/map-style.yaml. Eletrificação, bitola e outros dados das vias estão em config/MAGIC/system/.',
        station: 'Estação', trainLegend: 'Comboio: cor da linha, anel = pontualidade', legendHint: 'Clique numa entrada para esconder ou mostrar essas vias. As cores estão em map-style.yaml.', gradientHint: 'As cores entre os valores indicados misturam-se suavemente.',
        mapSection: 'Mapa', kindStation: 'Estação', kindLine: 'Linha', kindTrain: 'Comboio', kindRailway: 'Ferrovia',
        pStyle: 'Estilo', pRailway: 'Ferrovia', pUsage: 'Uso', pMaxSpeed: 'Velocidade máx.', pNone: 'nenhuma', pOneWay: 'sentido único', pLength: 'Comprimento', pElectrified: 'Eletrificada', pVoltage: 'Tensão',
        pGauge: 'Bitola', pOperator: 'Operador', pRef: 'Ref.', pSections: 'Secções', pRoutes: 'Linhas', pRailId: 'ID da via', pTo: 'Para', pService: 'Serviço', rail: 'Via',
        railHint: 'A velocidade, o comprimento e a forma vêm do MTR. Adicione o ID da via aos trackIds de uma secção em config/MAGIC/system/*.json para definir a eletrificação, a bitola e mais.',
        delayedCount: '{n} com atraso' },
  fr: { search: 'Rechercher', searchMap: 'Rechercher gares, lignes, trains, voies', legend: 'Légende', layers: 'Style de carte et couches', show: 'Afficher',
        layerTrains: 'Trains', layerStations: 'Gares', layerLabels: 'Noms', byService: 'Trains par service', panel: 'Panneau en direct',
        zoomIn: 'Zoom avant', zoomOut: 'Zoom arrière', north: 'Nord en haut', fitAll: 'Afficher tout le réseau', mapConfig: 'Configuration de la carte',
        station: 'Gare', mapSection: 'Carte', kindStation: 'Gare', kindLine: 'Ligne', kindTrain: 'Train', kindRailway: 'Voie', delayedCount: '{n} en retard' },
  nl: { search: 'Zoeken', searchMap: 'Zoek stations, lijnen, treinen, spoorlijnen', legend: 'Legenda', layers: 'Kaartstijl en lagen', show: 'Tonen',
        layerTrains: 'Treinen', layerStations: 'Stations', layerLabels: 'Namen', byService: 'Treinen per dienst', panel: 'Livepaneel',
        zoomIn: 'Inzoomen', zoomOut: 'Uitzoomen', north: 'Noorden boven', fitAll: 'Hele net tonen', mapConfig: 'Kaartinstellingen',
        station: 'Station', mapSection: 'Kaart', kindStation: 'Station', kindLine: 'Lijn', kindTrain: 'Trein', kindRailway: 'Spoorlijn', delayedCount: '{n} vertraagd' },
  pl: { search: 'Szukaj', searchMap: 'Szukaj stacji, linii, pociągów, tras', legend: 'Legenda', layers: 'Styl mapy i warstwy', show: 'Pokaż',
        layerTrains: 'Pociągi', layerStations: 'Stacje', layerLabels: 'Nazwy', byService: 'Pociągi według rodzaju', panel: 'Panel na żywo',
        zoomIn: 'Przybliż', zoomOut: 'Oddal', north: 'Północ u góry', fitAll: 'Pokaż całą sieć', mapConfig: 'Ustawienia mapy',
        station: 'Stacja', mapSection: 'Mapa', kindStation: 'Stacja', kindLine: 'Linia', kindTrain: 'Pociąg', kindRailway: 'Linia kolejowa' },
  cs: { search: 'Hledat', searchMap: 'Hledat stanice, linky, vlaky, tratě', legend: 'Legenda', layers: 'Styl mapy a vrstvy', show: 'Zobrazit',
        layerTrains: 'Vlaky', layerStations: 'Stanice', layerLabels: 'Názvy', byService: 'Vlaky podle druhu', panel: 'Živý panel',
        zoomIn: 'Přiblížit', zoomOut: 'Oddálit', north: 'Sever nahoru', fitAll: 'Zobrazit celou síť', mapConfig: 'Nastavení mapy',
        station: 'Stanice', mapSection: 'Mapa', kindStation: 'Stanice', kindLine: 'Linka', kindTrain: 'Vlak', kindRailway: 'Trať' },
  ru: { search: 'Поиск', searchMap: 'Поиск станций, линий, поездов, путей', legend: 'Легенда', layers: 'Стиль карты и слои', show: 'Показать',
        layerTrains: 'Поезда', layerStations: 'Станции', layerLabels: 'Названия', byService: 'Поезда по типу', panel: 'Панель онлайн',
        zoomIn: 'Приблизить', zoomOut: 'Отдалить', north: 'Север вверху', fitAll: 'Показать всю сеть', mapConfig: 'Настройки карты',
        station: 'Станция', mapSection: 'Карта', kindStation: 'Станция', kindLine: 'Линия', kindTrain: 'Поезд', kindRailway: 'Железная дорога' },
  zh: { search: '搜索', searchMap: '搜索车站、线路、列车、铁路', legend: '图例', layers: '地图样式和图层', show: '显示',
        layerTrains: '列车', layerStations: '车站', layerLabels: '名称', byService: '按服务类型显示列车', panel: '实时面板',
        zoomIn: '放大', zoomOut: '缩小', north: '正北朝上', fitAll: '显示整个线网', mapConfig: '地图设置',
        station: '车站', mapSection: '地图', kindStation: '车站', kindLine: '线路', kindTrain: '列车', kindRailway: '铁路', delayedCount: '{n} 列晚点' },
  ko: { search: '검색', searchMap: '역, 노선, 열차, 철도 검색', legend: '범례', layers: '지도 스타일 및 레이어', show: '표시',
        layerTrains: '열차', layerStations: '역', layerLabels: '이름', byService: '서비스별 열차', panel: '실시간 패널',
        zoomIn: '확대', zoomOut: '축소', north: '북쪽 위로', fitAll: '전체 노선망 보기', mapConfig: '지도 설정',
        station: '역', mapSection: '지도', kindStation: '역', kindLine: '노선', kindTrain: '열차', kindRailway: '철도', delayedCount: '지연 {n}대' },
  ja: { search: '検索', searchMap: '駅・路線・列車・鉄道を検索', legend: '凡例', layers: '地図スタイルとレイヤー', show: '表示',
        layerTrains: '列車', layerStations: '駅', layerLabels: '名称', byService: '種別ごとの列車', panel: 'ライブパネル',
        zoomIn: '拡大', zoomOut: '縮小', north: '北を上に', fitAll: '路線網全体を表示', mapConfig: '地図の設定',
        station: '駅', mapSection: '地図', kindStation: '駅', kindLine: '路線', kindTrain: '列車', kindRailway: '鉄道', delayedCount: '遅延 {n} 本' },
  es: { search: 'Buscar', searchMap: 'Buscar estaciones, líneas, trenes, vías', legend: 'Leyenda', layers: 'Estilo del mapa y capas', show: 'Mostrar',
        layerTrains: 'Trenes', layerStations: 'Estaciones', layerLabels: 'Nombres', byService: 'Trenes por servicio', panel: 'Panel en directo',
        zoomIn: 'Acercar', zoomOut: 'Alejar', north: 'Norte arriba', fitAll: 'Mostrar toda la red', mapConfig: 'Configuración del mapa',
        station: 'Estación', mapSection: 'Mapa', kindStation: 'Estación', kindLine: 'Línea', kindTrain: 'Tren', kindRailway: 'Vía', delayedCount: '{n} con retraso' }
};
/* Station arrivals (timetable). */
var I18N_ARR = {
  en: { inHours: 'in {h} h {m} min', inHoursOnly: 'in {h} h', arrivalsTitle: 'Next arrivals', inMin: 'in {n} min', arrNow: 'now', scheduled: 'Scheduled', terminates: 'terminates here', platformN: 'Platform {n}', noArrivals: 'No trains scheduled in the next 24 hours.', arrivalsLoading: 'Loading the timetable…' },
  'pt-PT': { inHours: 'daqui a {h} h {m} min', inHoursOnly: 'daqui a {h} h', arrivalsTitle: 'Próximas chegadas', inMin: 'daqui a {n} min', arrNow: 'agora', scheduled: 'Programado', terminates: 'termina aqui', platformN: 'Plataforma {n}', noArrivals: 'Nenhum comboio programado nas próximas 24 horas.', arrivalsLoading: 'A carregar o horário…' },
  fr: { inHours: 'dans {h} h {m}', inHoursOnly: 'dans {h} h', arrivalsTitle: 'Prochaines arrivées', inMin: 'dans {n} min', arrNow: 'maintenant', scheduled: 'Prévu', terminates: 'terminus', platformN: 'Voie {n}', noArrivals: 'Aucun train prévu dans les prochaines 24 heures.', arrivalsLoading: 'Chargement de l’horaire…' },
  nl: { inHours: 'over {h} u {m} min', inHoursOnly: 'over {h} u', arrivalsTitle: 'Volgende aankomsten', inMin: 'over {n} min', arrNow: 'nu', scheduled: 'Gepland', terminates: 'eindigt hier', platformN: 'Spoor {n}', noArrivals: 'Geen treinen gepland in de komende 24 uur.', arrivalsLoading: 'Dienstregeling laden…' },
  pl: { inHours: 'za {h} godz. {m} min', inHoursOnly: 'za {h} godz.', arrivalsTitle: 'Najbliższe przyjazdy', inMin: 'za {n} min', arrNow: 'teraz', scheduled: 'Planowo', terminates: 'kończy bieg', platformN: 'Peron {n}', noArrivals: 'Brak pociągów w ciągu najbliższych 24 godzin.', arrivalsLoading: 'Wczytywanie rozkładu…' },
  cs: { inHours: 'za {h} h {m} min', inHoursOnly: 'za {h} h', arrivalsTitle: 'Nejbližší příjezdy', inMin: 'za {n} min', arrNow: 'nyní', scheduled: 'Podle plánu', terminates: 'končí zde', platformN: 'Nástupiště {n}', noArrivals: 'V příštích 24 hodinách nejede žádný vlak.', arrivalsLoading: 'Načítání jízdního řádu…' },
  ru: { inHours: 'через {h} ч {m} мин', inHoursOnly: 'через {h} ч', arrivalsTitle: 'Ближайшие прибытия', inMin: 'через {n} мин', arrNow: 'сейчас', scheduled: 'По расписанию', terminates: 'конечная', platformN: 'Платформа {n}', noArrivals: 'В ближайшие 24 часа поездов нет.', arrivalsLoading: 'Загрузка расписания…' },
  zh: { inHours: '{h} 小时 {m} 分钟后', inHoursOnly: '{h} 小时后', arrivalsTitle: '即将到站', inMin: '{n} 分钟后', arrNow: '即将进站', scheduled: '计划', terminates: '终点站', platformN: '{n} 站台', noArrivals: '未来 24 小时内没有列车。', arrivalsLoading: '正在加载时刻表…' },
  ko: { inHours: '{h}시간 {m}분 후', inHoursOnly: '{h}시간 후', arrivalsTitle: '다음 도착', inMin: '{n}분 후', arrNow: '곧 도착', scheduled: '예정', terminates: '종착', platformN: '{n}번 승강장', noArrivals: '앞으로 24시간 동안 예정된 열차가 없습니다.', arrivalsLoading: '시간표 불러오는 중…' },
  ja: { inHours: '{h}時間{m}分後', inHoursOnly: '{h}時間後', arrivalsTitle: '次の到着', inMin: '{n}分後', arrNow: 'まもなく', scheduled: '予定', terminates: '当駅止まり', platformN: '{n}番線', noArrivals: '今後24時間に到着する列車はありません。', arrivalsLoading: '時刻表を読み込み中…' },
  es: { inHours: 'en {h} h {m} min', inHoursOnly: 'en {h} h', arrivalsTitle: 'Próximas llegadas', inMin: 'en {n} min', arrNow: 'ahora', scheduled: 'Programado', terminates: 'termina aquí', platformN: 'Andén {n}', noArrivals: 'No hay trenes previstos en las próximas 24 horas.', arrivalsLoading: 'Cargando el horario…' }
};
/* Players on the map. */
var I18N_PLAYERS = {
  en: { locate: 'Locate', playersOnline: 'Players online', noPlayers: 'No players online.', playersOff: 'This server does not show players on the map.', onTrain: 'On a train', notOnTrain: 'Not on a train', followPlayer: 'Follow player', followingPlayer: 'Following player', viewTrain: 'View train', position: 'Position', height: 'Height', onBoard: 'On board', layerPlayers: 'Players', kindPlayer: 'Player' },
  'pt-PT': { locate: 'Localizar', playersOnline: 'Jogadores online', noPlayers: 'Nenhum jogador online.', playersOff: 'Este servidor não mostra os jogadores no mapa.', onTrain: 'Num comboio', notOnTrain: 'Fora de um comboio', followPlayer: 'Seguir jogador', followingPlayer: 'A seguir o jogador', viewTrain: 'Ver comboio', position: 'Posição', height: 'Altura', onBoard: 'A bordo', layerPlayers: 'Jogadores', kindPlayer: 'Jogador' },
  fr: { locate: 'Localiser', playersOnline: 'Joueurs en ligne', noPlayers: 'Aucun joueur en ligne.', playersOff: 'Ce serveur n’affiche pas les joueurs sur la carte.', onTrain: 'Dans un train', notOnTrain: 'Hors d’un train', followPlayer: 'Suivre le joueur', followingPlayer: 'Joueur suivi', viewTrain: 'Voir le train', position: 'Position', height: 'Altitude', onBoard: 'À bord', layerPlayers: 'Joueurs', kindPlayer: 'Joueur' },
  nl: { locate: 'Zoeken', playersOnline: 'Spelers online', noPlayers: 'Geen spelers online.', playersOff: 'Deze server toont geen spelers op de kaart.', onTrain: 'In een trein', notOnTrain: 'Niet in een trein', followPlayer: 'Speler volgen', followingPlayer: 'Speler wordt gevolgd', viewTrain: 'Trein bekijken', position: 'Positie', height: 'Hoogte', onBoard: 'Aan boord', layerPlayers: 'Spelers', kindPlayer: 'Speler' },
  pl: { locate: 'Znajdź', playersOnline: 'Gracze online', noPlayers: 'Brak graczy online.', playersOff: 'Ten serwer nie pokazuje graczy na mapie.', onTrain: 'W pociągu', notOnTrain: 'Poza pociągiem', followPlayer: 'Śledź gracza', followingPlayer: 'Śledzenie gracza', viewTrain: 'Pokaż pociąg', position: 'Pozycja', height: 'Wysokość', onBoard: 'Na pokładzie', layerPlayers: 'Gracze', kindPlayer: 'Gracz' },
  cs: { locate: 'Najít', playersOnline: 'Hráči online', noPlayers: 'Žádní hráči online.', playersOff: 'Tento server nezobrazuje hráče na mapě.', onTrain: 'Ve vlaku', notOnTrain: 'Mimo vlak', followPlayer: 'Sledovat hráče', followingPlayer: 'Sleduji hráče', viewTrain: 'Zobrazit vlak', position: 'Poloha', height: 'Výška', onBoard: 'Na palubě', layerPlayers: 'Hráči', kindPlayer: 'Hráč' },
  ru: { locate: 'Найти', playersOnline: 'Игроки онлайн', noPlayers: 'Нет игроков онлайн.', playersOff: 'Этот сервер не показывает игроков на карте.', onTrain: 'В поезде', notOnTrain: 'Не в поезде', followPlayer: 'Следить за игроком', followingPlayer: 'Слежение за игроком', viewTrain: 'Показать поезд', position: 'Позиция', height: 'Высота', onBoard: 'На борту', layerPlayers: 'Игроки', kindPlayer: 'Игрок' },
  zh: { locate: '定位', playersOnline: '在线玩家', noPlayers: '没有在线玩家。', playersOff: '此服务器不在地图上显示玩家。', onTrain: '在列车上', notOnTrain: '不在列车上', followPlayer: '跟随玩家', followingPlayer: '正在跟随玩家', viewTrain: '查看列车', position: '位置', height: '高度', onBoard: '车上', layerPlayers: '玩家', kindPlayer: '玩家' },
  ko: { locate: '위치 찾기', playersOnline: '접속 중인 플레이어', noPlayers: '접속 중인 플레이어가 없습니다.', playersOff: '이 서버는 지도에 플레이어를 표시하지 않습니다.', onTrain: '열차 탑승 중', notOnTrain: '열차 밖', followPlayer: '플레이어 따라가기', followingPlayer: '플레이어 따라가는 중', viewTrain: '열차 보기', position: '위치', height: '높이', onBoard: '탑승자', layerPlayers: '플레이어', kindPlayer: '플레이어' },
  ja: { locate: '位置を探す', playersOnline: 'オンラインのプレイヤー', noPlayers: 'オンラインのプレイヤーはいません。', playersOff: 'このサーバーは地図にプレイヤーを表示しません。', onTrain: '乗車中', notOnTrain: '乗車していません', followPlayer: 'プレイヤーを追跡', followingPlayer: 'プレイヤーを追跡中', viewTrain: '列車を表示', position: '位置', height: '高さ', onBoard: '乗車中のプレイヤー', layerPlayers: 'プレイヤー', kindPlayer: 'プレイヤー' },
  es: { locate: 'Localizar', playersOnline: 'Jugadores en línea', noPlayers: 'No hay jugadores en línea.', playersOff: 'Este servidor no muestra jugadores en el mapa.', onTrain: 'En un tren', notOnTrain: 'Fuera de un tren', followPlayer: 'Seguir al jugador', followingPlayer: 'Siguiendo al jugador', viewTrain: 'Ver tren', position: 'Posición', height: 'Altura', onBoard: 'A bordo', layerPlayers: 'Jugadores', kindPlayer: 'Jugador' }
};
/* Map editor (an admin tool: English, Portuguese and Russian; other languages show English). */
var I18N_EDITOR = {
  en: { edTitle: 'Map editor', edSignedIn: 'Signed in as {name}', edSelection: 'Selection', edSelected: { one: '{n} rail selected', other: '{n} rails selected' },
        edNone: 'Click rails to select them, or Shift-drag (or "Select area") to select an area.', edSelectArea: 'Select area', edPicking: 'Drag on the map…', edClear: 'Clear',
        edArea: 'Area {a}', edCategory: 'Category', edCurrent: 'Now on the selection', edMixed: 'mixed', edUnset: 'not set',
        edName: 'Section name', edApplyTo: 'Apply to', edApplyRails: 'The selected rails ({n})', edApplyArea: 'The area (also rails built there later)',
        edSave: 'Save as new section', edSaveChanges: 'Save changes', edCancel: 'Cancel', edSections: 'Sections in {c}', edNoSections: 'No sections yet.',
        edShow: 'Show', edEdit: 'Edit', edDelete: 'Delete', edDeleteConfirm: 'Delete the section "{n}"?', edDefault: 'Default (rails no section matches)', edSaveDefault: 'Save default',
        edSaved: 'Saved.', edError: 'Not saved: {e}', edSignIn: 'Sign in to edit', edTokenHint: 'Type /magic auth in game and open the link it gives, or enter its 6-digit code here.',
        edTokenPh: 'Token or code', edSignInBtn: 'Sign in', edNotAllowed: 'You are signed in but may not edit. Ask an admin to add you to dashboard_auth.json.',
        edPriority: 'A rail takes the first section that matches it; new sections go to the top.', edEditing: 'Editing "{n}"', edAddField: 'Add a field', edFieldName: 'field name',
        edBy: 'by {n}', edRails: '{n} rails', edRoutes: '{n} routes', edAreaShort: 'area', edNoMatch: 'matches nothing', edNeedSel: 'Select rails or an area first.',
        edNoName: 'Give the section a name.',
        f_electrified: 'Electrification', f_voltage: 'Voltage (V)', f_frequency: 'Frequency (Hz, 0 = DC)', f_gauge: 'Gauge (mm)', f_railway: 'Type of railway', f_usage: 'Usage',
        f_operator: 'Operator', f_operatorShort: 'Operator (short)', f_ref: 'Reference' },
  'pt-PT': { edTitle: 'Editor do mapa', edSignedIn: 'Sessão iniciada como {name}', edSelection: 'Seleção', edSelected: { one: '{n} via selecionada', other: '{n} vias selecionadas' },
        edNone: 'Clique nas vias para as selecionar, ou arraste com Shift (ou "Selecionar área") para selecionar uma área.', edSelectArea: 'Selecionar área', edPicking: 'Arraste no mapa…', edClear: 'Limpar',
        edArea: 'Área {a}', edCategory: 'Categoria', edCurrent: 'Valores atuais da seleção', edMixed: 'misto', edUnset: 'sem valor',
        edName: 'Nome da secção', edApplyTo: 'Aplicar a', edApplyRails: 'Vias selecionadas ({n})', edApplyArea: 'A área (também vias construídas lá mais tarde)',
        edSave: 'Guardar como secção nova', edSaveChanges: 'Guardar alterações', edCancel: 'Cancelar', edSections: 'Secções em {c}', edNoSections: 'Ainda não há secções.',
        edShow: 'Mostrar', edEdit: 'Editar', edDelete: 'Apagar', edDeleteConfirm: 'Apagar a secção "{n}"?', edDefault: 'Predefinição (vias sem secção)', edSaveDefault: 'Guardar predefinição',
        edSaved: 'Guardado.', edError: 'Não guardado: {e}', edSignIn: 'Iniciar sessão para editar', edTokenHint: 'Escreva /magic auth no jogo e abra o link, ou introduza aqui o código de 6 dígitos.',
        edTokenPh: 'Token ou código', edSignInBtn: 'Entrar', edNotAllowed: 'Tem sessão iniciada mas não pode editar. Peça a um admin para o adicionar ao dashboard_auth.json.',
        edPriority: 'Cada via usa a primeira secção que lhe corresponde; as secções novas ficam no topo.', edEditing: 'A editar "{n}"', edAddField: 'Adicionar campo', edFieldName: 'nome do campo',
        edBy: 'por {n}', edRails: '{n} vias', edRoutes: '{n} linhas', edAreaShort: 'área', edNoMatch: 'não corresponde a nada', edNeedSel: 'Selecione vias ou uma área primeiro.',
        edNoName: 'Dê um nome à secção.',
        f_electrified: 'Eletrificação', f_voltage: 'Tensão (V)', f_frequency: 'Frequência (Hz, 0 = DC)', f_gauge: 'Bitola (mm)', f_railway: 'Tipo de ferrovia', f_usage: 'Uso',
        f_operator: 'Operador', f_operatorShort: 'Operador (curto)', f_ref: 'Referência' }
};
/* Russian editor texts (GeoRailways builders asked for them). */
I18N_EDITOR.ru = { edTitle: 'Редактор карты', edSignedIn: 'Вы вошли как {name}', edSelection: 'Выделение', edSelected: { one: 'Выбран {n} путь', few: 'Выбрано {n} пути', many: 'Выбрано {n} путей', other: 'Выбрано {n} пути' },
        edNone: 'Нажмите на пути, чтобы выбрать их, или выделите область с Shift (или кнопкой «Выделить область»). Правый клик или двойной клик вне области снимает выделение.',
        edSelectArea: 'Выделить область', edPicking: 'Проведите по карте…', edClear: 'Очистить',
        edArea: 'Область {a}', edCategory: 'Категория', edCurrent: 'Сейчас у выделения', edMixed: 'разные', edUnset: 'не задано',
        edName: 'Название раздела', edApplyTo: 'Применить к', edApplyRails: 'Выбранным путям ({n})', edApplyArea: 'Области (и путям, построенным там позже)',
        edSave: 'Сохранить как новый раздел', edSaveChanges: 'Сохранить изменения', edCancel: 'Отмена', edSections: 'Разделы в {c}', edNoSections: 'Разделов пока нет.',
        edShow: 'Показать', edEdit: 'Изменить', edDelete: 'Удалить', edDeleteConfirm: 'Удалить раздел «{n}»?', edDefault: 'По умолчанию (пути без раздела)', edSaveDefault: 'Сохранить по умолчанию',
        edSaved: 'Сохранено.', edError: 'Не сохранено: {e}', edSignIn: 'Войдите, чтобы редактировать',
        edTokenHint: 'Введите /magic auth в игре и откройте ссылку или введите здесь код.',
        edTokenPh: 'Код', edSignInBtn: 'Войти', edNotAllowed: 'Вы вошли, но не можете редактировать. Попросите администратора добавить вас в dashboard_auth.json.',
        edPriority: 'Путь берёт первый подходящий раздел; новые разделы добавляются наверх.', edEditing: 'Изменение «{n}»', edAddField: 'Добавить поле', edFieldName: 'название поля',
        edBy: 'автор: {n}', edRails: 'путей: {n}', edRoutes: 'маршрутов: {n}', edAreaShort: 'область', edNoMatch: 'ни с чем не совпадает', edNeedSel: 'Сначала выберите пути или область.',
        edNoName: 'Дайте разделу название.',
        f_electrified: 'Электрификация', f_voltage: 'Напряжение (В)', f_frequency: 'Частота (Гц, 0 = постоянный ток)', f_gauge: 'Ширина колеи (мм)', f_railway: 'Тип дороги', f_usage: 'Назначение',
        f_operator: 'Оператор', f_operatorShort: 'Оператор (кратко)', f_ref: 'Обозначение' };
/* Sign-in is only with /magic auth now (the link it gives, or its 6-digit code). */
I18N_EDITOR.en.edTokenPh = 'Code';
I18N_EDITOR.en.edNone = 'Click rails to select them, or Shift-drag (or "Select area") to select an area. A right click, or a double click outside the area, clears the selection.';
I18N_EDITOR['pt-PT'].edTokenPh = 'Código';
I18N_EDITOR['pt-PT'].edNone = 'Clique nas vias para as selecionar, ou arraste com Shift (ou "Selecionar área") para selecionar uma área. Um clique direito, ou um duplo clique fora da área, limpa a seleção.';
Object.keys(I18N_EDITOR).forEach(function(code){ Object.keys(I18N_EDITOR[code]).forEach(function(k){ I18N[code][k] = I18N_EDITOR[code][k]; }); });

Object.keys(I18N_PLAYERS).forEach(function(code){ Object.keys(I18N_PLAYERS[code]).forEach(function(k){ I18N[code][k] = I18N_PLAYERS[code][k]; }); });

Object.keys(I18N_ARR).forEach(function(code){ Object.keys(I18N_ARR[code]).forEach(function(k){ I18N[code][k] = I18N_ARR[code][k]; }); });

Object.keys(I18N_MAP).forEach(function(code){ Object.keys(I18N_MAP[code]).forEach(function(k){ I18N[code][k] = I18N_MAP[code][k]; }); });

/* Units, the map configuration window, the built-in map styles, the train window and the map editor's name, in
   every language (feedback from the GeoRailways test of 1.5.2). */
var I18N_UI = {
  en: { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Copy coordinates', copied: 'Copied: {t}', copyManually: 'Copy this text:', details: 'Details', edTitle: 'Map editor',
        style_infrastructure: 'Infrastructure', style_speed: 'Max speed', style_electrification: 'Electrification', style_gauge: 'Track gauge' },
  'pt-PT': { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Copiar coordenadas', copied: 'Copiado: {t}', copyManually: 'Copie este texto:', details: 'Detalhes',
        style_infrastructure: 'Infraestrutura', style_speed: 'Velocidade máxima', style_electrification: 'Eletrificação', style_gauge: 'Bitola' },
  fr: { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Copier les coordonnées', copied: 'Copié : {t}', copyManually: 'Copiez ce texte :', details: 'Détails', edTitle: 'Éditeur de carte',
        style_infrastructure: 'Infrastructure', style_speed: 'Vitesse maximale', style_electrification: 'Électrification', style_gauge: 'Écartement',
        bgSat: 'Saturation de la carte de fond', bgSatHint: 'La plus petite valeur rend la carte du monde grise, la plus grande montre les couleurs de Minecraft.',
        bgOpacity: 'Opacité de la carte de fond', bgOpacityHint: 'Visibilité de la carte du monde sous les voies.', useServer: 'Utiliser les réglages du serveur',
        configHint: 'Ces réglages sont enregistrés dans ce navigateur uniquement. Les valeurs du serveur, et toutes les couleurs et styles, sont dans config/MAGIC/config/map-style.yaml.',
        trainLegend: 'Train : couleur de la ligne, anneau = ponctualité', legendHint: 'Cliquez sur une entrée pour masquer ou afficher ces voies.', gradientHint: 'Les couleurs entre les valeurs indiquées se mélangent.' },
  nl: { kmh: '{n} km/u', lateMin: '+{n} min', copyCoords: 'Coördinaten kopiëren', copied: 'Gekopieerd: {t}', copyManually: 'Kopieer deze tekst:', details: 'Details', edTitle: 'Kaarteditor',
        style_infrastructure: 'Infrastructuur', style_speed: 'Maximumsnelheid', style_electrification: 'Elektrificatie', style_gauge: 'Spoorwijdte',
        bgSat: 'Verzadiging van de achtergrondkaart', bgSatHint: 'De laagste waarde maakt de wereldkaart grijs, de hoogste toont de kleuren van Minecraft.',
        bgOpacity: 'Dekking van de achtergrondkaart', bgOpacityHint: 'Hoe sterk de wereldkaart onder het spoor te zien is.', useServer: 'Instellingen van de server gebruiken',
        configHint: 'Deze instellingen worden alleen in deze browser bewaard. De standaardwaarden van de server, en alle kleuren en stijlen, staan in config/MAGIC/config/map-style.yaml.',
        trainLegend: 'Trein: kleur van de lijn, ring = stiptheid', legendHint: 'Klik op een regel om dat spoor te verbergen of te tonen.', gradientHint: 'Kleuren tussen de genoemde waarden lopen in elkaar over.' },
  pl: { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Kopiuj współrzędne', copied: 'Skopiowano: {t}', copyManually: 'Skopiuj ten tekst:', details: 'Szczegóły', edTitle: 'Edytor mapy',
        style_infrastructure: 'Infrastruktura', style_speed: 'Prędkość maksymalna', style_electrification: 'Elektryfikacja', style_gauge: 'Rozstaw szyn',
        bgSat: 'Nasycenie mapy w tle', bgSatHint: 'Najmniejsza wartość daje szarą mapę świata, największa pokazuje kolory Minecrafta.',
        bgOpacity: 'Krycie mapy w tle', bgOpacityHint: 'Jak mocno mapa świata jest widoczna pod torami.', useServer: 'Użyj ustawień serwera',
        configHint: 'Te ustawienia są zapisane tylko w tej przeglądarce. Ustawienia domyślne serwera oraz wszystkie kolory i style są w config/MAGIC/config/map-style.yaml.',
        trainLegend: 'Pociąg: kolor linii, obwódka = punktualność', legendHint: 'Kliknij pozycję, aby ukryć lub pokazać te tory.', gradientHint: 'Kolory między podanymi wartościami płynnie się przenikają.',
        delayedCount: 'opóźnione: {n}' },
  cs: { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Kopírovat souřadnice', copied: 'Zkopírováno: {t}', copyManually: 'Zkopírujte tento text:', details: 'Podrobnosti', edTitle: 'Editor mapy',
        style_infrastructure: 'Infrastruktura', style_speed: 'Nejvyšší rychlost', style_electrification: 'Elektrizace', style_gauge: 'Rozchod',
        bgSat: 'Sytost podkladové mapy', bgSatHint: 'Nejmenší hodnota zobrazí mapu světa šedě, největší v barvách Minecraftu.',
        bgOpacity: 'Krytí podkladové mapy', bgOpacityHint: 'Jak výrazně je mapa světa vidět pod tratěmi.', useServer: 'Použít nastavení serveru',
        configHint: 'Tato nastavení se ukládají jen v tomto prohlížeči. Výchozí hodnoty serveru a všechny barvy a styly jsou v config/MAGIC/config/map-style.yaml.',
        trainLegend: 'Vlak: barva linky, kroužek = dochvilnost', legendHint: 'Kliknutím na položku tyto koleje skryjete nebo zobrazíte.', gradientHint: 'Barvy mezi uvedenými hodnotami plynule přecházejí.',
        delayedCount: 'zpožděné: {n}' },
  ru: { kmh: '{n} км/ч', lateMin: '+{n} мин', copyCoords: 'Копировать координаты', copied: 'Скопировано: {t}', copyManually: 'Скопируйте этот текст:', details: 'Подробнее',
        style_infrastructure: 'Инфраструктура', style_speed: 'Макс. скорость', style_electrification: 'Электрификация', style_gauge: 'Ширина колеи',
        bgSat: 'Насыщенность фоновой карты', bgSatHint: 'Минимальное значение делает карту мира серой, максимальное показывает цвета Minecraft.',
        bgOpacity: 'Непрозрачность фоновой карты', bgOpacityHint: 'Насколько сильно карта мира видна под путями.', useServer: 'Использовать настройки сервера',
        configHint: 'Эти настройки сохраняются только в этом браузере. Настройки сервера по умолчанию, а также все цвета и стили находятся в config/MAGIC/config/map-style.yaml. Электрификация, ширина колеи и другие данные путей — в config/MAGIC/system/.',
        trainLegend: 'Поезд: цвет линии, кольцо = пунктуальность', legendHint: 'Нажмите на строку, чтобы скрыть или показать эти пути. Цвета задаются в map-style.yaml.',
        gradientHint: 'Цвета между указанными значениями плавно переходят друг в друга.', delayedCount: 'с опозданием: {n}',
        pStyle: 'Стиль', pRailway: 'Дорога', pUsage: 'Назначение', pMaxSpeed: 'Макс. скорость', pNone: 'нет', pOneWay: 'в одну сторону', pLength: 'Длина', pElectrified: 'Электрификация',
        pVoltage: 'Напряжение', pGauge: 'Колея', pOperator: 'Оператор', pRef: 'Обозначение', pSections: 'Разделы', pRoutes: 'Маршруты', pRailId: 'ID пути', pTo: 'До', pService: 'Тип', rail: 'Путь',
        railHint: 'Скорость, длина и форма берутся из MTR. Добавьте ID пути в trackIds раздела в config/MAGIC/system/*.json, чтобы задать электрификацию, колею и другое.' },
  zh: { kmh: '{n} km/h', lateMin: '+{n} 分钟', copyCoords: '复制坐标', copied: '已复制：{t}', copyManually: '请复制此文本：', details: '详情', edTitle: '地图编辑器',
        style_infrastructure: '基础设施', style_speed: '最高速度', style_electrification: '电气化', style_gauge: '轨距',
        bgSat: '背景地图饱和度', bgSatHint: '最小值使世界地图变为灰色，最大值显示 Minecraft 的颜色。', bgOpacity: '背景地图不透明度', bgOpacityHint: '世界地图在铁路下方显示的强度。',
        useServer: '使用服务器设置', configHint: '这些设置仅保存在此浏览器中。服务器默认值以及所有颜色和样式位于 config/MAGIC/config/map-style.yaml。',
        trainLegend: '列车：线路颜色，外圈 = 准点情况', legendHint: '点击条目可隐藏或显示这些轨道。', gradientHint: '所列数值之间的颜色平滑过渡。' },
  ko: { kmh: '{n} km/h', lateMin: '+{n}분', copyCoords: '좌표 복사', copied: '복사됨: {t}', copyManually: '이 텍스트를 복사하세요:', details: '자세히', edTitle: '지도 편집기',
        style_infrastructure: '인프라', style_speed: '최고 속도', style_electrification: '전철화', style_gauge: '궤간',
        bgSat: '배경 지도 채도', bgSatHint: '가장 낮은 값은 월드 지도를 회색으로, 가장 높은 값은 Minecraft 색상으로 보여 줍니다.', bgOpacity: '배경 지도 불투명도', bgOpacityHint: '선로 아래에 월드 지도가 보이는 정도입니다.',
        useServer: '서버 설정 사용', configHint: '이 설정은 이 브라우저에만 저장됩니다. 서버 기본값과 모든 색상 및 스타일은 config/MAGIC/config/map-style.yaml에 있습니다.',
        trainLegend: '열차: 노선 색, 테두리 = 정시성', legendHint: '항목을 클릭하면 해당 선로를 숨기거나 표시합니다.', gradientHint: '표시된 값 사이의 색은 자연스럽게 이어집니다.' },
  ja: { kmh: '{n} km/h', lateMin: '+{n}分', copyCoords: '座標をコピー', copied: 'コピーしました: {t}', copyManually: 'このテキストをコピーしてください:', details: '詳細', edTitle: '地図エディター',
        style_infrastructure: 'インフラ', style_speed: '最高速度', style_electrification: '電化', style_gauge: '軌間',
        bgSat: '背景地図の彩度', bgSatHint: '最小値でワールドマップが灰色に、最大値で Minecraft の色になります。', bgOpacity: '背景地図の不透明度', bgOpacityHint: '線路の下にワールドマップがどれだけ見えるか。',
        useServer: 'サーバーの設定を使う', configHint: 'これらの設定はこのブラウザーにのみ保存されます。サーバーの既定値とすべての色・スタイルは config/MAGIC/config/map-style.yaml にあります。',
        trainLegend: '列車：路線の色、輪 = 定時性', legendHint: '項目をクリックすると、その線路を表示／非表示にします。', gradientHint: '記載された値の間の色はなめらかに変化します。' },
  es: { kmh: '{n} km/h', lateMin: '+{n} min', copyCoords: 'Copiar coordenadas', copied: 'Copiado: {t}', copyManually: 'Copia este texto:', details: 'Detalles', edTitle: 'Editor del mapa',
        style_infrastructure: 'Infraestructura', style_speed: 'Velocidad máxima', style_electrification: 'Electrificación', style_gauge: 'Ancho de vía',
        bgSat: 'Saturación del mapa de fondo', bgSatHint: 'El valor más bajo deja el mapa del mundo en gris, el más alto muestra los colores de Minecraft.',
        bgOpacity: 'Opacidad del mapa de fondo', bgOpacityHint: 'Cuánto se ve el mapa del mundo bajo las vías.', useServer: 'Usar los ajustes del servidor',
        configHint: 'Estos ajustes se guardan solo en este navegador. Los valores del servidor, y todos los colores y estilos, están en config/MAGIC/config/map-style.yaml.',
        trainLegend: 'Tren: color de la línea, anillo = puntualidad', legendHint: 'Haz clic en una entrada para ocultar o mostrar esas vías.', gradientHint: 'Los colores entre los valores indicados se mezclan suavemente.' }
};
Object.keys(I18N_UI).forEach(function(code){ Object.keys(I18N_UI[code]).forEach(function(k){ I18N[code][k] = I18N_UI[code][k]; }); });

/* The built-in legend entries of map-style.yaml and the railway/usage values of the rail data (the line types). */
var I18N_RAIL = {
  en: { lg_siding: 'Siding, depot or spare track', lg_hsr: 'High-speed line', lg_subway: 'Subway', lg_lightRail: 'Light rail', lg_tram: 'Tram', lg_monorail: 'Monorail',
        lg_funicular: 'Funicular', lg_miniature: 'Miniature railway', lg_narrow: 'Narrow gauge', lg_main: 'Main line', lg_branch: 'Branch line',
        lg_industrial: 'Industrial line / spur', lg_military: 'Military', lg_tourism: 'Tourism / heritage', lg_other: 'Other', lg_unknown: 'Unknown',
        lg_noData: 'Line without rail data', lg_notElectrified: 'Not electrified', lg_deelectrified: 'De-electrified', lg_elConstruction: 'Electrification under construction',
        lg_elProposed: 'Electrification proposed', lg_elUnknownV: 'Electrified, voltage unknown', lg_above25: 'Above 25 kV ~', lg_15to25: '15 kV to 25 kV ~',
        lg_below15: 'Below 15 kV ~', lg_15to3: '1.5 kV to 3 kV =', lg_1to15: '1 kV to 1.5 kV =', lg_750to1: '750 V to 1 kV =', lg_below750: 'Below 750 V =',
        val_rail: 'Railway', val_industrial: 'Industrial', val_test: 'Test track', val_spur: 'Spur' },
  'pt-PT': { lg_siding: 'Resguardo, depósito ou via sem serviço', lg_hsr: 'Linha de alta velocidade', lg_subway: 'Metropolitano', lg_lightRail: 'Metro ligeiro', lg_tram: 'Elétrico', lg_monorail: 'Monocarril',
        lg_funicular: 'Funicular', lg_miniature: 'Comboio em miniatura', lg_narrow: 'Via estreita', lg_main: 'Linha principal', lg_branch: 'Ramal',
        lg_industrial: 'Linha industrial / ramal particular', lg_military: 'Militar', lg_tourism: 'Turística / histórica', lg_other: 'Outras', lg_unknown: 'Desconhecido',
        lg_noData: 'Linha sem dados de via', lg_notElectrified: 'Não eletrificada', lg_deelectrified: 'Deseletrificada', lg_elConstruction: 'Eletrificação em construção',
        lg_elProposed: 'Eletrificação prevista', lg_elUnknownV: 'Eletrificada, tensão desconhecida', lg_above25: 'Acima de 25 kV ~', lg_15to25: '15 kV a 25 kV ~',
        lg_below15: 'Abaixo de 15 kV ~', lg_15to3: '1,5 kV a 3 kV =', lg_1to15: '1 kV a 1,5 kV =', lg_750to1: '750 V a 1 kV =', lg_below750: 'Abaixo de 750 V =',
        val_rail: 'Ferrovia', val_industrial: 'Industrial', val_test: 'Via de ensaio', val_spur: 'Ramal particular' },
  fr: { lg_siding: 'Voie de service, dépôt ou voie de garage', lg_hsr: 'Ligne à grande vitesse', lg_subway: 'Métro', lg_lightRail: 'Métro léger', lg_tram: 'Tramway', lg_monorail: 'Monorail',
        lg_funicular: 'Funiculaire', lg_miniature: 'Chemin de fer miniature', lg_narrow: 'Voie étroite', lg_main: 'Ligne principale', lg_branch: 'Ligne secondaire',
        lg_industrial: 'Ligne industrielle / embranchement', lg_military: 'Militaire', lg_tourism: 'Touristique / patrimoniale', lg_other: 'Autres', lg_unknown: 'Inconnu',
        lg_noData: 'Ligne sans données de voie', lg_notElectrified: 'Non électrifiée', lg_deelectrified: 'Désélectrifiée', lg_elConstruction: 'Électrification en construction',
        lg_elProposed: 'Électrification en projet', lg_elUnknownV: 'Électrifiée, tension inconnue', lg_above25: 'Plus de 25 kV ~', lg_15to25: '15 kV à 25 kV ~',
        lg_below15: 'Moins de 15 kV ~', lg_15to3: '1,5 kV à 3 kV =', lg_1to15: '1 kV à 1,5 kV =', lg_750to1: '750 V à 1 kV =', lg_below750: 'Moins de 750 V =',
        val_rail: 'Chemin de fer', val_industrial: 'Industrielle', val_test: "Voie d'essai", val_spur: 'Embranchement' },
  nl: { lg_siding: 'Opstel-, depot- of reservespoor', lg_hsr: 'Hogesnelheidslijn', lg_subway: 'Metro', lg_lightRail: 'Lightrail', lg_tram: 'Tram', lg_monorail: 'Monorail',
        lg_funicular: 'Kabelspoorweg', lg_miniature: 'Miniatuurspoorweg', lg_narrow: 'Smalspoor', lg_main: 'Hoofdlijn', lg_branch: 'Zijlijn',
        lg_industrial: 'Industrielijn / aansluiting', lg_military: 'Militair', lg_tourism: 'Toeristisch / museumlijn', lg_other: 'Overig', lg_unknown: 'Onbekend',
        lg_noData: 'Lijn zonder spoorgegevens', lg_notElectrified: 'Niet geëlektrificeerd', lg_deelectrified: 'Gedeëlektrificeerd', lg_elConstruction: 'Elektrificatie in aanleg',
        lg_elProposed: 'Elektrificatie gepland', lg_elUnknownV: 'Geëlektrificeerd, spanning onbekend', lg_above25: 'Boven 25 kV ~', lg_15to25: '15 kV tot 25 kV ~',
        lg_below15: 'Onder 15 kV ~', lg_15to3: '1,5 kV tot 3 kV =', lg_1to15: '1 kV tot 1,5 kV =', lg_750to1: '750 V tot 1 kV =', lg_below750: 'Onder 750 V =',
        val_rail: 'Spoorweg', val_industrial: 'Industrie', val_test: 'Testbaan', val_spur: 'Aansluiting' },
  pl: { lg_siding: 'Bocznica, zajezdnia lub tor odstawczy', lg_hsr: 'Linia dużych prędkości', lg_subway: 'Metro', lg_lightRail: 'Kolej lekka', lg_tram: 'Tramwaj', lg_monorail: 'Kolej jednoszynowa',
        lg_funicular: 'Kolej linowo-terenowa', lg_miniature: 'Kolejka miniaturowa', lg_narrow: 'Kolej wąskotorowa', lg_main: 'Linia magistralna', lg_branch: 'Linia lokalna',
        lg_industrial: 'Linia przemysłowa / bocznica', lg_military: 'Wojskowa', lg_tourism: 'Turystyczna / zabytkowa', lg_other: 'Inne', lg_unknown: 'Nieznane',
        lg_noData: 'Linia bez danych o torach', lg_notElectrified: 'Niezelektryfikowana', lg_deelectrified: 'Zdeelektryfikowana', lg_elConstruction: 'Elektryfikacja w budowie',
        lg_elProposed: 'Planowana elektryfikacja', lg_elUnknownV: 'Zelektryfikowana, napięcie nieznane', lg_above25: 'Powyżej 25 kV ~', lg_15to25: 'Od 15 kV do 25 kV ~',
        lg_below15: 'Poniżej 15 kV ~', lg_15to3: 'Od 1,5 kV do 3 kV =', lg_1to15: 'Od 1 kV do 1,5 kV =', lg_750to1: 'Od 750 V do 1 kV =', lg_below750: 'Poniżej 750 V =',
        val_rail: 'Kolej', val_industrial: 'Przemysłowa', val_test: 'Tor doświadczalny', val_spur: 'Bocznica' },
  cs: { lg_siding: 'Odstavná kolej, depo nebo rezervní kolej', lg_hsr: 'Vysokorychlostní trať', lg_subway: 'Metro', lg_lightRail: 'Lehké metro', lg_tram: 'Tramvaj', lg_monorail: 'Monorail',
        lg_funicular: 'Pozemní lanovka', lg_miniature: 'Miniaturní železnice', lg_narrow: 'Úzkorozchodná trať', lg_main: 'Hlavní trať', lg_branch: 'Vedlejší trať',
        lg_industrial: 'Průmyslová trať / vlečka', lg_military: 'Vojenská', lg_tourism: 'Turistická / historická', lg_other: 'Ostatní', lg_unknown: 'Neznámé',
        lg_noData: 'Trať bez údajů o kolejích', lg_notElectrified: 'Neelektrizovaná', lg_deelectrified: 'Deelektrizovaná', lg_elConstruction: 'Elektrizace ve výstavbě',
        lg_elProposed: 'Plánovaná elektrizace', lg_elUnknownV: 'Elektrizovaná, napětí neznámé', lg_above25: 'Nad 25 kV ~', lg_15to25: '15 kV až 25 kV ~',
        lg_below15: 'Pod 15 kV ~', lg_15to3: '1,5 kV až 3 kV =', lg_1to15: '1 kV až 1,5 kV =', lg_750to1: '750 V až 1 kV =', lg_below750: 'Pod 750 V =',
        val_rail: 'Železnice', val_industrial: 'Průmyslová', val_test: 'Zkušební trať', val_spur: 'Vlečka' },
  ru: { lg_siding: 'Отстойный путь, депо или запасной путь', lg_hsr: 'Высокоскоростная линия', lg_subway: 'Метро', lg_lightRail: 'Лёгкое метро', lg_tram: 'Трамвай', lg_monorail: 'Монорельс',
        lg_funicular: 'Фуникулёр', lg_miniature: 'Миниатюрная железная дорога', lg_narrow: 'Узкоколейка', lg_main: 'Магистральная линия', lg_branch: 'Второстепенная линия',
        lg_industrial: 'Промышленная линия / подъездной путь', lg_military: 'Военная', lg_tourism: 'Туристическая / историческая', lg_other: 'Прочие', lg_unknown: 'Неизвестно',
        lg_noData: 'Линия без данных о путях', lg_notElectrified: 'Не электрифицирована', lg_deelectrified: 'Деэлектрифицирована', lg_elConstruction: 'Электрификация строится',
        lg_elProposed: 'Электрификация планируется', lg_elUnknownV: 'Электрифицирована, напряжение неизвестно', lg_above25: 'Выше 25 кВ ~', lg_15to25: 'От 15 до 25 кВ ~',
        lg_below15: 'Ниже 15 кВ ~', lg_15to3: 'От 1,5 до 3 кВ =', lg_1to15: 'От 1 до 1,5 кВ =', lg_750to1: 'От 750 В до 1 кВ =', lg_below750: 'Ниже 750 В =',
        val_rail: 'Железная дорога', val_industrial: 'Промышленная', val_test: 'Испытательный путь', val_spur: 'Подъездной путь' },
  zh: { lg_siding: '侧线、车辆段或备用线', lg_hsr: '高速铁路', lg_subway: '地铁', lg_lightRail: '轻轨', lg_tram: '有轨电车', lg_monorail: '单轨',
        lg_funicular: '缆索铁路', lg_miniature: '微型铁路', lg_narrow: '窄轨铁路', lg_main: '干线', lg_branch: '支线',
        lg_industrial: '工业线 / 专用线', lg_military: '军用', lg_tourism: '观光 / 遗产铁路', lg_other: '其他', lg_unknown: '未知',
        lg_noData: '无线路数据的线路', lg_notElectrified: '非电气化', lg_deelectrified: '已撤销电气化', lg_elConstruction: '电气化在建',
        lg_elProposed: '电气化规划中', lg_elUnknownV: '已电气化，电压未知', lg_above25: '25 kV 以上 ~', lg_15to25: '15 kV 至 25 kV ~',
        lg_below15: '15 kV 以下 ~', lg_15to3: '1.5 kV 至 3 kV =', lg_1to15: '1 kV 至 1.5 kV =', lg_750to1: '750 V 至 1 kV =', lg_below750: '750 V 以下 =',
        val_rail: '铁路', val_industrial: '工业', val_test: '试验线', val_spur: '专用线' },
  ko: { lg_siding: '측선, 차량기지 또는 예비 선로', lg_hsr: '고속선', lg_subway: '지하철', lg_lightRail: '경전철', lg_tram: '노면전차', lg_monorail: '모노레일',
        lg_funicular: '강삭철도', lg_miniature: '미니어처 철도', lg_narrow: '협궤', lg_main: '간선', lg_branch: '지선',
        lg_industrial: '산업선 / 전용선', lg_military: '군용', lg_tourism: '관광 / 보존 철도', lg_other: '기타', lg_unknown: '알 수 없음',
        lg_noData: '선로 데이터가 없는 노선', lg_notElectrified: '비전철화', lg_deelectrified: '전철화 해제', lg_elConstruction: '전철화 공사 중',
        lg_elProposed: '전철화 계획', lg_elUnknownV: '전철화, 전압 알 수 없음', lg_above25: '25 kV 초과 ~', lg_15to25: '15–25 kV ~',
        lg_below15: '15 kV 미만 ~', lg_15to3: '1.5–3 kV =', lg_1to15: '1–1.5 kV =', lg_750to1: '750 V–1 kV =', lg_below750: '750 V 미만 =',
        val_rail: '철도', val_industrial: '산업', val_test: '시험선', val_spur: '전용선' },
  ja: { lg_siding: '側線・車両基地・予備線', lg_hsr: '高速鉄道', lg_subway: '地下鉄', lg_lightRail: 'ライトレール', lg_tram: '路面電車', lg_monorail: 'モノレール',
        lg_funicular: 'ケーブルカー', lg_miniature: 'ミニチュア鉄道', lg_narrow: '狭軌鉄道', lg_main: '幹線', lg_branch: '支線',
        lg_industrial: '産業線・専用線', lg_military: '軍用', lg_tourism: '観光・保存鉄道', lg_other: 'その他', lg_unknown: '不明',
        lg_noData: '線路データのない路線', lg_notElectrified: '非電化', lg_deelectrified: '電化廃止', lg_elConstruction: '電化工事中',
        lg_elProposed: '電化計画', lg_elUnknownV: '電化・電圧不明', lg_above25: '25 kV 超 ~', lg_15to25: '15–25 kV ~',
        lg_below15: '15 kV 未満 ~', lg_15to3: '1.5–3 kV =', lg_1to15: '1–1.5 kV =', lg_750to1: '750 V–1 kV =', lg_below750: '750 V 未満 =',
        val_rail: '鉄道', val_industrial: '産業', val_test: '試験線', val_spur: '専用線' },
  es: { lg_siding: 'Apartadero, depósito o vía muerta', lg_hsr: 'Línea de alta velocidad', lg_subway: 'Metro', lg_lightRail: 'Metro ligero', lg_tram: 'Tranvía', lg_monorail: 'Monorraíl',
        lg_funicular: 'Funicular', lg_miniature: 'Ferrocarril en miniatura', lg_narrow: 'Vía estrecha', lg_main: 'Línea principal', lg_branch: 'Ramal',
        lg_industrial: 'Línea industrial / desvío particular', lg_military: 'Militar', lg_tourism: 'Turística / histórica', lg_other: 'Otras', lg_unknown: 'Desconocido',
        lg_noData: 'Línea sin datos de vía', lg_notElectrified: 'No electrificada', lg_deelectrified: 'Deselectrificada', lg_elConstruction: 'Electrificación en construcción',
        lg_elProposed: 'Electrificación prevista', lg_elUnknownV: 'Electrificada, tensión desconocida', lg_above25: 'Más de 25 kV ~', lg_15to25: 'De 15 kV a 25 kV ~',
        lg_below15: 'Menos de 15 kV ~', lg_15to3: 'De 1,5 kV a 3 kV =', lg_1to15: 'De 1 kV a 1,5 kV =', lg_750to1: 'De 750 V a 1 kV =', lg_below750: 'Menos de 750 V =',
        val_rail: 'Ferrocarril', val_industrial: 'Industrial', val_test: 'Vía de pruebas', val_spur: 'Desvío particular' }
};
Object.keys(I18N_RAIL).forEach(function(code){ Object.keys(I18N_RAIL[code]).forEach(function(k){ I18N[code][k] = I18N_RAIL[code][k]; }); });

/* The attribution line at the bottom right: '<attribStyle> OpenRailwayMap <attribKey>'. */
I18N['en'].attribStyle = 'map style after the'; I18N['en'].attribKey = 'map key';
I18N['pt-PT'].attribStyle = 'estilo do mapa segundo a legenda do'; I18N['pt-PT'].attribKey = '';
I18N['fr'].attribStyle = 'style de carte d’après la légende de'; I18N['fr'].attribKey = '';
I18N['nl'].attribStyle = 'kaartstijl naar de legenda van'; I18N['nl'].attribKey = '';
I18N['pl'].attribStyle = 'styl mapy według legendy'; I18N['pl'].attribKey = '';
I18N['cs'].attribStyle = 'styl mapy podle legendy'; I18N['cs'].attribKey = '';
I18N['ru'].attribStyle = 'стиль карты по легенде'; I18N['ru'].attribKey = '';
I18N['zh'].attribStyle = '地图样式参照'; I18N['zh'].attribKey = '图例';
I18N['ko'].attribStyle = '지도 스타일:'; I18N['ko'].attribKey = '범례 기준';
I18N['ja'].attribStyle = '地図スタイルは'; I18N['ja'].attribKey = 'の凡例に準拠';
I18N['es'].attribStyle = 'estilo del mapa según la leyenda de'; I18N['es'].attribKey = '';

/* Service types of routes (train filters, popups). */
var CAT_I18N = {
  en: { train_normal: 'Passenger', train_metro: 'Metro', train_sbahn: 'Commuter', train_regional: 'Regional', train_intercity: 'Intercity', train_high_speed: 'High speed', train_light_rail: 'Light rail', train_tram: 'Tram', train_bus: 'Bus', train_trolleybus: 'Trolleybus', train_freight: 'Freight' },
  ru: { train_normal: 'Пассажирский', train_metro: 'Метро', train_sbahn: 'Городская электричка', train_regional: 'Региональный', train_intercity: 'Междугородний', train_high_speed: 'Скоростной', train_light_rail: 'Лёгкое метро', train_tram: 'Трамвай', train_bus: 'Автобус', train_trolleybus: 'Троллейбус', train_freight: 'Грузовой' },
  'pt-PT': { train_normal: 'Passageiros', train_metro: 'Metro', train_sbahn: 'Suburbano', train_regional: 'Regional', train_intercity: 'Intercidades', train_high_speed: 'Alta velocidade', train_light_rail: 'Metro ligeiro', train_tram: 'Elétrico', train_bus: 'Autocarro', train_trolleybus: 'Troleicarro', train_freight: 'Mercadorias' }
};

/* The viewer's language: the one they picked, else the browser's, else English. */
function detect(stored){
  if (stored && I18N[stored]) return stored;
  var list = navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || 'en'];
  for (var i = 0; i < list.length; i++) {
    var l = String(list[i] || '');
    if (I18N[l]) return l;
    var base = l.split('-')[0].toLowerCase();
    if (base === 'pt') return 'pt-PT';
    if (I18N[base]) return base;
  }
  return 'en';
}

function Texts(lang){ this.lang = I18N[lang] ? lang : 'en'; }
Texts.prototype.fill = function(text, vars){ return String(text).replace(/\{(\w+)\}/g, function(_, k){ return vars && vars[k] != null ? vars[k] : ''; }); };
Texts.prototype.tx = function(key, vars){
  var text = I18N[this.lang] && I18N[this.lang][key] != null ? I18N[this.lang][key] : I18N.en[key];
  return this.fill(text == null ? key : text, vars);
};
/* Plural with the language's own rules (Polish, Czech and Russian have few/many forms). */
Texts.prototype.tn = function(key, n){
  var forms = (I18N[this.lang] && I18N[this.lang][key]) || I18N.en[key], cat = 'other';
  try { cat = new Intl.PluralRules(this.lang).select(n); } catch (e) {}
  return this.fill(forms[cat] || forms.other, { n: n });
};
Texts.prototype.cat = function(key){ return (CAT_I18N[this.lang] || {})[key] || CAT_I18N.en[key] || key; };

global.MagicMapI18n = { LANGS: LANGS, I18N: I18N, detect: detect, Texts: Texts };
})(window);

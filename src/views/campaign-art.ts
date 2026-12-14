import type { BookPath } from "../core/book-campaign";
import type { BookId } from "../core/wordbooks";

type Illustration = { file: string; description: string };
type ChapterArt = { cover?: Illustration; scenes: readonly Illustration[] };

function illustration(file: string, description: string): Illustration {
  return { file, description };
}

const school = illustration("moon-school.webp", "校门后的蓝白色教学楼");
const schoolHall = illustration("school-hall.webp", "阳光穿过校舍走廊的长窗");
const schoolYard = illustration("school-yard.webp", "教学楼前的空操场");
const classroom = illustration("school-classroom.webp", "面向黑板的一排排课桌");
const artRoom = illustration("school-atelier.webp", "美术教室里的桌椅和黑板");
const stage = illustration("auditorium.webp", "灯架下的空舞台和台阶");
const storage = illustration("storage-room.webp", "库房窗边叠放的器材");
const shelves = illustration("archive-shelves.webp", "阅览室入口的借阅台和书架");
const meeting = illustration("meeting-room.webp", "窗前围着茶几摆放的沙发");
const microphones = illustration("microphone-room.webp", "木墙前摆着话筒的长桌");
const clinic = illustration("clinic.webp", "窗边设有隔帘的医务室");
const station = illustration("station.webp", "车站入口前的砖铺广场");
const rainyStation = illustration("salt-station-rain.webp", "昏暗雨色中的车站入口");
const highRoad = illustration("salt-upper-road.webp", "阴天下沿围墙转弯的街道");
const sideStreet = illustration("riverside-road.webp", "两旁是住宅的弯道");
const shops = illustration("shopping-street.webp", "沿街排列着店面的步道");
const storefront = illustration("shopfront.webp", "条纹遮阳棚下的街边小店");
const cafe = illustration("cafe-terrace.webp", "咖啡馆门前的桌椅和黑板");
const rain = illustration("rainy-street.webp", "大雨中亮着红灯的街巷");
const river = illustration("bell-river.webp", "树木环绕的河道和水面上的木桥");
const bridge = illustration("bridge.webp", "两侧设有红色栏杆的桥面");
const bank = illustration("lake-park.webp", "沿着绿水伸展的木栈道");
const ship = illustration("ship-corridor.webp", "夕光映在船舱走道的门窗上");
const deck = illustration("ship-sunset.webp", "从船舷栏杆望出去的落日和水面");
const coast = illustration("salt-coast-dusk.webp", "晚霞下的沙滩与海面");
const harborMist = illustration("bg_cet6_harbor_mist.webp", "晨雾渔港木桩与灯影");
const dispatchOffice = illustration("bg_cet6_dispatch_office.webp", "南埠站旧调度室");

function gallery(cover: Illustration, ...scenes: Illustration[]): ChapterArt {
  return { cover, scenes };
}

type Routes = readonly [ChapterArt, ChapterArt, ChapterArt, ChapterArt];
const illustrations: Record<BookId, {
  opening: ChapterArt;
  briefing: ChapterArt;
  missions: Routes;
  hearing: ChapterArt;
  decision: ChapterArt;
  endings: Routes;
}> = {
  zk: {
    opening: gallery(school, schoolYard, schoolHall, stage),
    briefing: gallery(stage, schoolHall, artRoom, storage),
    missions: [
      gallery(stage, schoolHall, classroom),
      gallery(stage, artRoom, storage),
      gallery(schoolHall, school, stage),
      gallery(stage, storage, schoolHall),
    ],
    hearing: gallery(stage, storage, schoolHall),
    decision: gallery(schoolHall, stage, school),
    endings: [
      gallery(stage, classroom, schoolHall),
      gallery(stage, artRoom, schoolHall),
      gallery(stage, schoolHall, school),
      gallery(stage, storage, schoolYard),
    ],
  },
  gk: {
    opening: gallery(storage, meeting, shelves),
    briefing: gallery(shelves, storage, meeting),
    missions: [
      gallery(storage, shelves, meeting),
      gallery(meeting, sideStreet, storage),
      gallery(bridge, sideStreet, river),
      gallery(shops, storefront, storage),
    ],
    hearing: gallery(meeting, shelves, storage),
    decision: gallery(storage, meeting, shops),
    endings: [
      gallery(shelves, meeting, storage),
      gallery(meeting, stage, cafe),
      gallery(bridge, river, sideStreet),
      gallery(storefront, shops, stage),
    ],
  },
  cet4: {
    opening: gallery(microphones, shops, meeting, rain),
    briefing: gallery(meeting, microphones, station, shops),
    missions: [
      gallery(station, sideStreet, shops),
      gallery(storefront, storage, microphones),
      gallery(stage, storage, microphones),
      gallery(storefront, shops, cafe),
    ],
    hearing: gallery(microphones, meeting, stage),
    decision: gallery(microphones, stage, meeting),
    endings: [
      gallery(microphones, station, sideStreet),
      gallery(microphones, storefront, meeting),
      gallery(stage, microphones, storage),
      gallery(microphones, cafe, storefront),
    ],
  },
  cet6: {
    opening: gallery(rainyStation, dispatchOffice, highRoad),
    briefing: gallery(dispatchOffice, station, highRoad),
    missions: [
      gallery(harborMist, ship, deck),
      gallery(storage, bank, river),
      gallery(school, schoolHall, classroom),
      gallery(clinic, highRoad, station),
    ],
    hearing: gallery(microphones, dispatchOffice, highRoad, meeting),
    decision: gallery(rainyStation, meeting, microphones),
    endings: [
      gallery(harborMist, deck, coast),
      gallery(bank, storage, highRoad),
      gallery(classroom, schoolHall, highRoad),
      gallery(clinic, highRoad, station),
    ],
  },
  cet6_full: {
    opening: gallery(rainyStation, dispatchOffice, highRoad),
    briefing: gallery(dispatchOffice, station, highRoad),
    missions: [
      gallery(harborMist, ship, deck),
      gallery(storage, bank, river),
      gallery(school, schoolHall, classroom),
      gallery(clinic, highRoad, station),
    ],
    hearing: gallery(microphones, dispatchOffice, highRoad, meeting),
    decision: gallery(rainyStation, meeting, microphones),
    endings: [
      gallery(harborMist, deck, coast),
      gallery(bank, storage, highRoad),
      gallery(classroom, schoolHall, highRoad),
      gallery(clinic, highRoad, station),
    ],
  },
  ielts: {
    opening: gallery(bank, ship, station, cafe),
    briefing: gallery(ship, harborMist, meeting, bank),
    missions: [
      gallery(bank, bridge, ship),
      gallery(storage, ship, bank),
      gallery(river, bank, bridge),
      gallery(station, bank, ship),
    ],
    hearing: gallery(microphones, meeting, bank),
    decision: gallery(meeting, bridge, bank, ship),
    endings: [
      gallery(bank, bridge, station),
      gallery(storage, ship, bank),
      gallery(river, bank, bridge),
      gallery(ship, bank, station),
    ],
  },
  toefl: {
    opening: gallery(microphones, shelves, storage),
    briefing: gallery(meeting, shelves, microphones),
    missions: [
      gallery(microphones, meeting, shelves),
      gallery(microphones, schoolHall, meeting),
      gallery(microphones, shelves, bridge),
      gallery(shelves, storage, meeting),
    ],
    hearing: gallery(microphones, meeting, shelves),
    decision: gallery(meeting, shelves, storage, stage),
    endings: [
      gallery(shelves, stage, microphones),
      gallery(meeting, stage, shelves),
      gallery(stage, microphones, shelves),
      gallery(storage, shelves, meeting),
    ],
  },
};

export function chapterArt(book: BookId, path: BookPath): ChapterArt {
  const bookArt = illustrations[book];
  switch (path.length) {
    case 0: return bookArt.opening;
    case 1: return bookArt.briefing;
    case 2: return bookArt.missions[path[1]];
    case 3: return bookArt.hearing;
    case 4: return bookArt.decision;
    default: return bookArt.endings[path[1]];
  }
}

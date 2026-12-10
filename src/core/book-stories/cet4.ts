import type { BookStory } from '../book-story-types';
import openingExpansion from './expansions/cet4/1';
import briefingExpansion from './expansions/cet4/2';
import missionExpansion from './expansions/cet4/3';
import returnExpansion from './expansions/cet4/4';
import rehearsalExpansion from './expansions/cet4/5';
import endingExpansion from './expansions/cet4/6';

export default {
  title: ['The Second Line', '第二行留给你'],
  expansion: [openingExpansion, briefingExpansion, missionExpansion, returnExpansion, rehearsalExpansion, endingExpansion],
  aftermathPosition: 'after',
  opening: {
    title: ['Return to Sender', '退回寄件人'],
    text: [
      ['You were sorting the radio station’s last mail when a letter fell through the brass slot. It landed at your aunt’s feet. Mei picked it up, saw her own handwriting and put it under the leg of a table that had rocked all afternoon. The envelope was addressed to her brother Jian at the old bus depot. A red stamp said the address had closed. “It’s been walking round town for a month,” she said. “At least it found a job.” The table stood still.', '你正在整理广播站最后一批邮件，一封信从黄铜投信口掉了进来，正落在姨妈脚边。梅姨捡起来，看出是自己的字，就把信垫在晃了大半天的桌腿底下。收信人是她弟弟建，地址写的还是旧公交车场。红章上盖着“原址停用”。“在镇上转悠了一个月，”她说，“总算找着一份活儿。”桌子稳住了。'],
      ['At eight that evening River Street Radio would go live from this room for the last time. In the morning the district station would take over the frequency. Mei had presented the Saturday programme since you were five. You had heard her give school results, read out a lost dog’s favourite foods and fill six minutes when a guest took the wrong bus. When you asked what she planned to play for her last show, she opened a drawer and handed you a cassette. The label said SIDE DOOR, with MEI AND JIAN in smaller letters.', '当晚八点，河街广播将最后一次从这间屋里直播。第二天一早，区广播站就来接收频率。从你五岁起，每周六的节目都是梅姨主持。你听过她念学校比赛的结果，报走失的小狗爱吃什么，也听过她在嘉宾坐错车时硬撑了六分钟。你问最后一期打算放什么。她拉开抽屉，递过一盒磁带。签上写着《侧门》，底下两行小字是“梅、建”。'],
      ['Mei found a player and held the lid shut with two fingers. On the rehearsal tape her younger voice sang, “When you come in, leave the side door wide.” She waited two beats. You could hear the room around her, a soft chair creak and a breath close to the microphone. Then came the same two beats again. The tune ended in the middle of a bar. “That was his part,” she said. Jian had written the answer on the lining of his bus cap. He was meant to sing it live eighteen years ago, when the first show went out.', '梅姨找出一台录音机，用两根手指压住合不严的盖子。排练磁带里，她年轻时的声音唱道：“你进来时，把侧门敞开。”她等了两拍。录音里还听得见屋里的动静，一声轻轻的椅响，还有贴着话筒的呼吸。那两拍又空了一回，曲子断在半小节上。“该他唱的。”她说。建舅把接唱的词写在公交制服帽的衬里。十八年前播第一期节目时，两人原本约好在直播里合唱。'],
      ['“Did he come?” you asked. Mei pulled the envelope out from under the table. “I kept a chair for him until nine. After nine I stopped checking the time.” She had told him later that the studio was always open to him. He had wanted her to say she was sorry. She had wanted to know for what. In time those became the only two sentences either of them could say about the evening. Mei held out the sealed letter. “Try this one. I took a week to get it down to twelve words.”', '“他来了吗？”你问。梅姨从桌腿底下抽出那封信。“椅子给他留到九点。过了九点，我就不再看钟了。”后来她跟他说，演播室的门一直对他开着。他要她说声对不起。她问自己对不起他什么。日子久了，再提起那个晚上，两人来来回回也就这两句话。梅姨把没拆封的信递过来。“看看这次写的吧。我改了一个星期，才把它缩到这么短。”'],
    ],
  },
  openingChoice: {
    label: ['Open the returned letter with Mei', '和梅姨一起拆开退回的信'],
    consequence: ['You have her invitation to deliver before the last broadcast: “Come Saturday. The second line is yours, if you still want it.”', '你带上她的邀请，赶在最后一期播出前送到：“周六来吧。第二行还留给你，只要你愿意唱。”'],
  },
  briefing: {
    title: ['Four Stops Before Eight', '八点前的四个去处'],
    text: [
      ['The moving crew took the station’s big clock off the wall. Behind it, in pencil, someone had written the time for the first programme: EIGHT SHARP. Ben, tonight’s producer, checked the smaller clock on his desk. He was preparing the last show and the story of the first one had a hole in it. “I’ve left six minutes after the introduction,” he said. “Bring me something we can hear in this room before seven, and we’ll work out what comes next.”', '搬东西的人把墙上的大钟摘下来。钟后头有人用铅笔写过首播时间：“八点整。”负责今晚节目的小本低头看了看桌上的小钟。最后一期正在准备，第一期的故事却还缺了一截。“我在开场后头留了六分钟，”他说，“七点前，带点儿真能在这屋里听见的东西回来，咱们再定后面的安排。”'],
      ['You had already spoken to the new bus office. Jian drove one of three buses waiting at the end of the line. Mei wrote a spare copy of her invitation for a dispatcher to deliver in case you went elsewhere. She left the address blank this time. Then she gave you the opening night programme. The engineer still ran a repair shop. The theatre manager had kept the show’s running order. The tune itself had started at the bakery, where Jian used to wait between early shifts with a guitar across his knees.', '你已经打过电话给新调度室。终点站停着三辆车，其中一辆是建舅开的。梅姨把邀请另抄了一份，托调度员捎去，免得你要去别的地方。这一次她没填地址。接着她把首播那天的节目单给你。那时的调音师还开着修理铺，剧场经理留着当晚的节目流程。那段旋律最早出自面包房，建舅以前两个早班之间常在那里等，膝上横着一把吉他。'],
      ['“I could call all four places,” you said. Ben pointed to the little speaker on his desk, which made everyone on a call sound equally far away. He could send a postcard or request a photograph from each of them. With one afternoon left, you could make one visit and be there long enough to listen. Mei put the open letter inside the programme. “If somebody asks, you can tell them I’m scared of playing it.” She pressed a hand flat on the rocking table. “You can tell them in my own words.”', '“四处我都可以打电话。”你说。小本指了指桌上那只小音箱。不管谁从电话那头说话，经它一放，都像隔得一样远。他可以给四处都寄张明信片，也能托人各发张照片过来。只剩一个下午，你只来得及亲自去一个地方，好好听上一阵。梅姨把拆开的信夹进节目单。“要是有人问，你就说我有点怕放那盒带子。”她一手压住又晃起来的桌子。“就照我的原话说。”'],
    ],
  },
  missions: [
    {
      choice: {
        label: ['Find Jian at the end of the bus line', '到终点站去找建舅'],
        consequence: ['Deliver the letter yourself and learn why he missed his entrance.', '亲手把信交给他，问明他当年为什么没能按时上场。'],
      },
      chapter: {
        title: ['Three Buses in a Row', '一排三辆车'],
        text: [
          ['At the end of the line three buses faced the same green fence. Jian sat in the middle one with two oranges in his lunch box. He finished the one he had peeled and put the other in his coat pocket when he saw the envelope. “It went to the old place, did it?” He made room for you on the front seat. It had a view of the fence and, between its bars, a flat patch where the depot had once stood.', '终点站的三辆车都朝着同一道绿栏杆。建舅坐在中间那辆车里，饭盒里有两个橘子。看见信封，他吃完了剥开的那个，把另一个装进外套口袋。“送到老地方去了吧？”他让出前排一个位子。坐在那里望出去，隔着栏杆能看见一片平地，从前的公交车场就在那儿。'],
          ['He still had the route card from opening night in a small photograph album. The bridge had closed for repairs without warning. He had made two extra trips along the hill road to get factory workers home. At eight the station had switched to travel notices. When a passenger turned up her little radio on Jian’s last trip, a dance record was playing. “I got to the station at nine and two minutes,” he said. “The side door was locked. I took that for an answer.” He looked down at Mei’s letter. “I was too proud to try the front.”', '首播那天的路单他还留着，夹在一本小相册里。那天桥上临时动工封路，他绕山路多跑了两趟，才把工人送回家。八点时广播站改播交通通知。最后一趟车上，有位乘客把小收音机开大了，里头正放着一首舞曲。“我到广播站是九点零二分，”他说，“侧门锁着。我就当她是给我回话了。”他低头看梅姨的信。“那时候要面子，连正门也不肯去试试。”'],
          ['He read the note again and put it behind the route card. You asked if he would tell the story on the show. “I can tell it where the bus is parked,” he said. The mechanic in the next bay was testing the bell passengers used to ask for a stop. Jian tapped two fingers on the seat, picking up the sound. There was enough time for him to record a first-person account, or he could show you what he used to do at every stop and let the passengers have their own part in it.', '他把短信又读了一遍，夹到路单后面。你问他愿不愿意在节目里讲那天的事。“车停稳了，我就能讲。”他说。隔壁车位的修理工正在试乘客下车用的铃。建舅听着响声，两根手指在座位上跟着敲。他来得及录下自己那晚的经历，也可以带你走一遍当年的下车流程，让车上的人也出一份声。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Let Jian tell the story from the driver’s seat', '让建舅坐在驾驶位上讲那一夜'],
            consequence: ['Mei can hear the exact time he arrived in his own voice.', '梅姨会亲耳听见他报出赶到广播站的时间。'],
          },
          hearing: [
            ['At the sound check Ben played the recording from the parked bus. Jian had shut the doors at first. Then a mechanic had called to ask if he wanted tea, and he had opened them again. From the speaker came two cups settling on the dashboard just before he said, “Nine and two.” Mei raised her hand as if she meant to stop the recording. By the time Ben saw it, she had put it down.', '试音时，小本放出车停着时录的那段。建舅开头关了车门，后来修理工在外头喊他喝不喝茶，他又把门开了。音箱里先传来两只杯子落在仪表台上的响声，接着才是那句“九点零二分”。梅姨抬起手，像是想叫人停一下。小本看过来时，她已经放下了。'],
            ['Jian arrived while Ben was putting his name on the track. Mei fetched a chair. “Nine and two?” she said. “Give or take the time it took me to run down the street.” He tested the chair before he sat. Behind the glass Ben played that moment once more, and this time the two of them laughed at the noise the second cup had made.', '小本给那段录音填名字时，建舅到了。梅姨搬来一把椅子。“九点零二分？”她说。“还得算上我沿街跑过来的工夫，差不了多少。”他坐以前先试了试椅子稳不稳。玻璃那头，小本把那一段重放了一次。这回听到第二只杯子落下去的响声，两个人都笑了。'],
          ],
          proceed: {
            label: ['Keep Jian’s account for the introduction', '把建舅的讲述留作节目开场'],
            consequence: ['The broadcast opens with what he remembers, down to those two minutes.', '节目会从他的回忆讲起，连那两分钟也保留。'],
          },
          decisionLead: ['When Ben asked what else from the bus he could put on air, Jian took the old card out of his pocket. Mei said she had still been in the building after nine. Jian turned the card over and wrote the time he had reached the door. He left the card face down between them. “If we play your tape,” he said, “I can tell them the rest from here.”', '小本问，车上的事还有什么能播。建舅从口袋里掏出旧路单。梅姨说，过了九点，她人还在楼里。建舅翻过路单，写下自己到门口的时间，把写了字的一面朝下，搁在两人中间。“要是放你的带子，”他说，“剩下的我可以坐这儿讲。”'],
          aftermath: ['The mechanic who had brought Jian his tea asked for a copy for the depot’s break room. Beside the old route card, Jian pinned a note with the address where his mail would reach him. He had already written the same address for Mei on the back of a paper ticket.', '给建舅端茶的修理工要了一份录音，打算放在车场休息室。建舅在旧路单旁钉了张条子，写着如今能收到信的地址。他早已在纸车票背面抄了一份给梅姨。'],
          outcomes: [
            [
              ['A driver asked Jian if the nine and two in the bus recording was the same time he meant when he answered Mei on the air. Jian said it was. He had read it from the clock above the station steps, after he stopped running.', '有个司机问建舅，车上录音里说的九点零二分，是不是他在节目里回答梅姨时说的那个时间。建舅说是。他跑到广播站台阶前停下来，抬头看了台阶上方的钟。'],
              ['The driver had a photograph of the old entrance. Jian brought Mei a copy. When she asked where he had caught his breath, he put his thumb on the bottom step. She left his thumb there while she told him where she had been sitting.', '那位司机有一张旧入口的照片。建舅给梅姨带去一张。她问他当时在哪儿喘的气，他就把拇指按在最下面一级台阶上。她让他的手指留在那里，慢慢说起自己那晚坐在哪儿。'],
            ],
            [
              ['The mechanic heard the account from the driver’s seat and stayed by the depot radio until the duet was over. On Saturday he asked Jian whether he could play the two pieces together at the staff supper. Jian told him to ask Mei too.', '修理工听见建舅坐在驾驶位上录的那段话，就守着车场的收音机一直听到合唱结束。周六，他问建舅，能不能在职工聚餐时把两段连起来放。建舅让他也问问梅姨。'],
              ['Mei went to supper with Jian and brought a cake in a tin. After the recording, the mechanic asked her for a song they all knew. Jian put his chair back against the wall to make room for a driver who had just come off duty.', '梅姨带着一铁盒蛋糕，跟建舅一块儿去了。录音放完，修理工请她唱首大家都会的歌。正好有个司机刚下班，建舅把自己的椅子往墙边挪了挪，给他腾出地方。'],
            ],
            [
              ['A driver who heard Jian’s account asked whether there was a recording of the song after the callers went home. Jian said the recorder had been off. The next time Mei came to the depot, he asked if they could sing just one verse for him.', '有个司机听了建舅的讲述，问来电的那一段结束以后唱的歌有没有录下来。建舅说录音机已经关了。梅姨下次来车场时，他问她愿不愿意一块儿给那位司机唱一段。'],
              ['The driver stopped washing his lunch box to listen. A bus was due in the bay before they could sing it again. He dried his hands, and Mei asked him to name a day when he could stay longer.', '那位司机停下手，没再刷饭盒，站着听完了。还来不及唱第二遍，就该有车进位了。他擦干手，梅姨问他哪天能多留一会儿。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Record a stop with the bell and the waiting passengers', '录下一次报站、铃响和等车人的声音'],
            consequence: ['Several people share the introduction. Jian can tell Mei the private details himself.', '开场由几个人共同完成，那些体己话由建舅亲口说给梅姨听。'],
          },
          hearing: [
            ['Ben played the stop bell, followed by a woman asking the driver to wait while she fetched her shopping. The sound had been made on a parked bus by people who had agreed to stay an extra minute. An older man called the factory stop by its old name. From her chair Mei called the new name back as if they were arguing across the aisle.', '小本放出下车铃声，接着有个女人请司机等等，她还要去拿买的东西。声音录于停着的车上，几位乘客都愿意多留一分钟。一个老人报工厂那站时，还用的老站名。梅姨坐在椅子上，回了一句新站名，仿佛两人只隔着车里的过道。'],
            ['Jian took the seat next to her and set the route card on her knee. He ran his finger along the two extra trips. You saw her turn the card sideways so both of them could read it. Ben went to restart the recording. Mei held up her hand until Jian had reached the place where he got off the bus and ran.', '建舅挨着她坐下，把路单放到她膝上，手指沿着多跑的那两趟往下划。你看见她把路单横过来，两个人都能读到。小本伸手要重放录音，梅姨抬手让他再等等，等建舅讲到下车往广播站跑的那一段。'],
          ],
          proceed: {
            label: ['Open with the recorded stop', '用录下的那一站开场'],
            consequence: ['The passengers and the bell establish the scene. Mei and Jian keep their conversation off the recording.', '由乘客和铃声把听众带到那一站，梅姨和建舅私下说的话留在屋里。'],
          },
          decisionLead: ['Ben marked the end of the introduction just after the bell. Mei asked whether he had written down the rest of Jian’s story. Ben showed her the blank space on his sheet. Jian drew the route card back towards himself. “Leave that part to me,” he said. He asked Mei how long she had waited. This time she answered before he looked down at the card.', '小本在铃声刚过的地方标了开场的结尾。梅姨问他有没有把建舅后来讲的事也记下来。小本把纸上的空白给她看。建舅把路单拉回自己面前。“那一段让我自己说吧。”他问梅姨等了多久。这一回，他还没低头看路单，她就答了。'],
          aftermath: ['The depot played the short piece at its next open day. You kept the old and new stop names in the recording. The man who used the old name stood beside the speaker and directed visitors to the right bus, calling it by either name on request.', '车场下次开放日放了这段录音。你把新旧站名都留了下来。还用老站名的那位老人就站在音箱旁，给参观的人指该坐哪辆车。人家问哪个名字，他就用哪个回答。'],
          outcomes: [
            [
              ['One of the passengers asked Jian what he had been reading from when he answered the old tape. “I wasn’t reading,” he said. She had heard her own shopping in the introduction and thought there might have been a script for him as well.', '一位乘客问建舅，他在节目里接那段旧录音时，是照着什么念的。“我没照着念。”他说。她在开头听见了自己买东西的那段，还以为建舅后来也有稿子。'],
              ['She offered to record another stop on a regular run. Jian waited until her bag was safely on the bus before he let her ring. He sent Mei the short piece with the sound of the doors opening still at the end.', '她提出在平时跑车时再录一站。建舅等她的袋子稳稳当当上了车，才让她按铃。他把那一小段发给梅姨，末尾还留着车门打开的声音。'],
            ],
            [
              ['The woman with the shopping told Jian that her grandson had taken the stop bell in the introduction for the start of the song. He wanted to know which stop the two singers would come to next. Jian asked him which one he could get to on his own.', '买东西的那位乘客告诉建舅，她孙子把开场的下车铃当成了歌曲的头一声，还想知道两个人接下来会唱到哪一站。建舅就问他，哪一站能自己走过去。'],
              ['The boy chose the library. Jian and Mei went there one afternoon and sang for the boy and his reading group. He had made them a paper bell to hold up before they began. Jian put it on the music stand.', '男孩选了图书馆。一个下午，建舅和梅姨过去唱给他和读书小组的孩子们听。他用纸做了个铃，要在他们开口前举起来。建舅把它放在谱架上。'],
            ],
            [
              ['The woman in the stop recording had tried to call the show and found the line busy. At the open day she told Jian what she had meant to say. The man who used the old stop name had once carried her shopping home after she hurt her wrist.', '录下那一站时说话的女人试着给节目打过电话，线路一直占着。车场开放那天，她把原本想在节目里说的话告诉了建舅。她有回伤了手腕，还是那个用老站名的男人帮她把东西拎回家的。'],
              ['Jian took her over to the speaker so she could thank him herself. The man offered to carry her bag again. This time she gave him one of the two handles and they walked out with it between them.', '建舅领她走到音箱旁，让她亲口道谢。老人说这次也帮她提吧。她把袋子的一个提手给了他，两人一人提一边，走了出去。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Visit the engineer in his repair shop', '去修理铺找当年的调音师'],
        consequence: ['Find out what listeners actually heard on the station’s first night.', '查清广播站首播那晚，听众到底听到了什么。'],
      },
      chapter: {
        title: ['The Song Behind the Weather', '天气预报后面的歌'],
        text: [
          ['Mr. Fan’s shop door opened against a pile of broken lamps. You squeezed through and told him why you had come. He switched off a radio that somebody had brought in with a loose dial. “It was a road bulletin,” he said before you had finished. He took a biscuit out of a cup and turned an old station log towards you. The bridge closure notice ran from eight until eight twenty. Mei’s name had a neat pencil stroke through it.', '范师傅铺门一开，就抵着一堆坏台灯。你侧身钻进去，说明来意。他关了手边的收音机，那是顾客送来修旋钮的。你还没说完，他就开了口：“临时播了路况。”他从杯里摸出一块饼干，把广播站的旧日志转给你看。封桥通知从八点播到八点二十，梅姨的名字上端端正正划了一道铅笔线。'],
          ['Fan had made a tape of the first broadcast to test a new receiver. He threaded it into a player at the back of the shop. The first announcer announced the news twice. A baby talked over the weather from somewhere near the recorder. Then Fan’s own younger voice came on and asked passengers to use the hill route. After the notices there was a click and a bright piece of dance music. He had played a record while the announcer looked for Jian. “I thought there’d be a better slot the week after,” Fan said. “I should have told your aunt who put the record on.”', '当年范师傅为了试一台新接收机，把首播录了下来。他在铺子里间把磁带装进机器。第一位播音员把新闻报了两遍。录音机旁不知哪儿有个小娃娃，叽叽呀呀盖过了天气预报。接着是范师傅年轻时的声音，请乘客改走山路。路况一完，咔哒一下，响起一段挺欢快的舞曲。那时播音员在找建舅，范师傅就放了唱片垫时间。“我想着下周能找个更好的时段，”他说，“该跟你姨妈说一声，那张唱片是我放的。”'],
          ['You put a copy of the tape on your recorder. Fan turned the dial on the repaired radio and a fine buzz rose between stations. He could remove most of the noise from his old recording for a short clear extract. He could also keep the rough sound and speak over the places where the words disappeared. Outside, a customer tried the door against the lamps. Fan held up five fingers through the glass and turned back to hear what you wanted.', '你把录音拷进随身的录音机。范师傅拧了拧修好的旋钮，两个台之间升起一阵细细的杂音。他可以去掉旧录音里大部分杂音，剪一段清楚的出来；也可以保留原来的响动，在听不清话的地方亲自讲两句。外头有顾客推门，门又抵到了灯堆。范师傅隔着玻璃比了个五，这才回过身，听你想选哪一种。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Clean a short extract with the road notice and the first record', '选出路况通知和第一首唱片，清理成一段'],
            consequence: ['The change of programme will be clear on small radios. Some sounds in the room will disappear.', '用小收音机也能听清节目是怎么换的，屋里的一些杂声会随之去掉。'],
          },
          hearing: [
            ['The extract came out so clearly that Mei recognised Fan before he reached the word “bridge.” Jian had arrived with the letter folded into his shirt pocket. He stood behind her and listened to the bright record burst out after the road bulletin. “I heard that on my bus,” he said. “I thought you’d picked it.”', '剪出来的一段很清楚，范师傅还没说到“桥”，梅姨就认出了他。建舅也到了，信折好放在衬衫口袋里。他站在梅姨身后，听着路况通知一完，那首欢快的唱片突然响起来。“我在车上听到的就是这个。”他说，“还以为是你挑的呢。”'],
            ['“I was the one with a hand on the turntable,” Fan said. He had come to help with the sound check and was sitting behind Ben. Mei turned round. “What did you do with the other hand?” He put it flat on the old log. “Held the page open in case he came.” Jian sat down and looked at it with her while Ben lowered the speaker.', '“手搭在唱机上的是我。”范师傅来帮忙试音，正坐在小本身后。梅姨转过身。“你另一只手呢？”他把另一只手平放在旧日志上。“按着这页，等他来了接着播。”建舅坐下来，和她一块儿看那一页，小本把音箱声音调低了些。'],
          ],
          proceed: {
            label: ['Use the clear extract in the first-show introduction', '用清理过的片段介绍首播那晚'],
            consequence: ['Listeners hear the road bulletin lead into the record that filled the gap.', '听众能听清路况通知如何接到了临时垫上的唱片。'],
          },
          decisionLead: ['Fan stopped Ben just before he put the extract away. In the clean version you could hear a record coming on, but you could not tell who had put it on. Fan slid the station log back across the desk. “I can stay long enough to tell them,” he said. Jian pulled the microphone nearest the board a little closer to Fan’s chair.', '小本要收起那段录音，范师傅叫他等等。清理过的录音里，听得清唱片什么时候响，却听不出是谁放的。范师傅把广播日志推回桌子那头。“我可以多留一会儿，自己跟听众说。”建舅把调音台边的话筒朝范师傅的椅子挪近了一点。'],
          resolution: {
            index: 0,
            choice: {
              label: ['Play the rehearsal tape and ask Jian and Fan to answer', '放排练磁带，请建舅和范师傅当面接话'],
              consequence: ['Jian can say what he made of the dance record. Fan can tell listeners who chose it.', '建舅可以说说当年听到舞曲时怎么想，范师傅则亲口告诉听众唱片是谁挑的。'],
            },
          },
          aftermath: ['Fan kept the full recording alongside the extract. On their shared label he made room under the engineer’s name for the station volunteer who had lent him the recorder. She recognised the record by its first two notes and supplied the name of the band.', '范师傅把完整录音和选段放在一起保存，还在共用的标签上，在调音师名字底下留了个位置，写上当年借他录音机的志愿者。那位志愿者听头两个音就认出了唱片，把乐队名也给补上了。'],
          outcomes: [
            [
              ['At the shop a retired announcer asked Fan to play the clean cut beside the part where Jian spoke. He had always thought he fetched the record himself. Fan showed him the pencil mark in the log and said he remembered the announcer going out to look for Jian.', '有位退休播音员来到铺里，请范师傅把清理过的选段和建舅说话的那段挨着放。他一直以为是自己取的唱片。范师傅给他看日志上的铅笔记号，说记得他出了门去找建舅。'],
              ['The announcer borrowed the log for an evening. When he brought it back, he handed Fan a loose sheet with the names of the places he had looked. Fan tucked it into the book at the page he used to hold open.', '播音员把日志借走了一晚。还回来时，他递给范师傅一张纸，上面写着自己找过的几个地方。范师傅把纸夹进当年用手按着的那一页。'],
            ],
            [
              ['A man brought in a radio he had nearly thrown away. On its small speaker he had heard the road notice give way to the record, and later both voices in the live song. He asked Fan whether he could make the dial stay in one place.', '有个男人带来一台差点扔掉的收音机。就靠那只小喇叭，他听清了路况通知接上唱片，后来现场合唱的两个声音也听见了。他问范师傅，能不能把旋钮修好，让它定得住。'],
              ['Fan cut a washer to fit it. The man lent the radio to the shop for a week and Fan used it to test other copies before he gave them out. He turned the volume down until he could hear the clock over the door.', '范师傅裁出一枚合适的垫圈。那人把收音机留在铺里借给他用一周，范师傅拿它试听别的拷贝，听过再送出去。他把音量调低，低到还能听见门上方的钟走动。'],
            ],
            [
              ['The woman who thanked Fan came in with the route sketched on the back of an old bill. She had heard the clean extract and wanted to know which words the station had used. Together they worked out where she had left the bus.', '打电话道谢的女人来时，带了张旧账单，背面画着当年的路线。她听了清理过的选段，想弄清广播站当时是怎么说的。两人一起找到了她下车的地方。'],
              ['Fan had forgotten there had been a stop by the shop where she worked. The following week she brought him a photograph of it. He made space beside the log, where a customer could look at it while waiting for change.', '范师傅已经忘了她上班的店旁边还有一站。下周，她给他带来一张那站的照片。他在日志旁边腾了个地方，顾客等找零时也能看一眼。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Keep the rough recording and have Fan guide the listeners through it', '保留原录音，请范师傅带听众听完'],
            consequence: ['The room and receiver stay audible. Fan takes the microphone to explain the gaps.', '原来的房间声和接收机杂音都会留着，由范师傅对着话筒讲清听不见的部分。'],
          },
          hearing: [
            ['The old tape began with a sound like frying. Mei leaned in as Fan reached the bridge notice. At the point where the baby covered three words, she held both hands out. “My coat had a stain right here,” she said. “His mother put him on my lap when I came out of the booth.” Fan left the tape running until the baby quieted down. From the door Jian said he remembered the coat.', '老录音一开头，像是在煎什么东西。范师傅念到封桥通知时，梅姨往前凑了凑。小娃娃盖住了三个字，她把两只手伸出来。“我外套就在这儿脏了一块。那孩子的妈妈等我从录音间出来，就把他放到我膝盖上。”范师傅让磁带继续转，直到小娃娃安静下来。建舅站在门边，说他记得那件外套。'],
            ['When the dance record began, Fan said, “This is where I made a decision in a hurry.” He tried the line twice. The second time he used “I” at the beginning, and Ben let the recording roll. Mei pulled the spare chair into the circle. Jian hung his jacket on it and sat down.', '舞曲响起时，范师傅说：“这里是我临时拿了个主意。”他把话试了两遍。第二遍一开口就说“我”，小本让机器接着录。梅姨把那把空椅子拉进圈里。建舅把外套搭上椅背，坐了下来。'],
          ],
          proceed: {
            label: ['Leave a microphone open for Fan’s account over the tape', '给范师傅留一路话筒，让他边放边讲'],
            consequence: ['Listeners hear the original sounds and the person who chose what went out over the air.', '听众既能听见当时的声音，也能听见那晚亲手换节目的人讲述。'],
          },
          decisionLead: ['When Ben gave Fan the introduction sheet, Fan crossed out the line that said the duet had been dropped. He wrote “I put a record on” above it, the way he had said it at the sound check. Jian asked whether he could keep his chair there once the introduction was over. Fan moved his own chair sideways so Jian could see Mei past the microphone.', '小本把开场稿递给范师傅。范师傅划掉“合唱取消”那行，在上面写了句“我放了张唱片”，和试音时说的一样。建舅问，开场讲完后，自己的椅子能不能还摆这儿。范师傅把椅子往旁边挪了挪，好让建舅越过话筒看见梅姨。'],
          aftermath: ['A caller identified the baby as her brother. Fan asked for her permission to add that detail to the recording’s label. She brought him the radio her mother had used that night, and waited on a stool while he checked the loose dial.', '有位听众打来电话，说录音里那个小娃娃是她弟弟。范师傅问她同不同意把这事补到标签上。她把母亲当晚用的那台收音机带到铺里，坐在小凳上等他检查松动的旋钮。'],
          outcomes: [
            [
              ['The woman who recognised her brother asked Fan for the part where he spoke over the old tape and the part where Jian answered Mei. She wanted to take both when she went to see her brother. Fan asked if he could come along.', '认出弟弟的女人找范师傅要了两段录音，一段是他随着旧磁带讲的话，一段是建舅回答梅姨的话。她去看弟弟时想带着。范师傅问能不能跟她一起去。'],
              ['Her brother listened twice and asked if the coat had really been stained. Fan had been at the board and could not say. He wrote down the question and took it to Mei, who remembered trying to wash the sleeve in the small sink.', '她弟弟听了两遍，问那件外套是不是真弄脏了。范师傅当时守着调音台，说不上来。他把问题记下来带给梅姨。她还记得，自己曾在小水池里搓洗那只袖子。'],
            ],
            [
              ['A young volunteer told Fan that hearing him explain the rough tape had helped her follow the duet. She could tell when a sound came from the room and when it came from the old recording. She asked if he would help with her first recording at the community hall.', '一位年轻志愿者告诉范师傅，听过他怎么讲那段带杂音的录音，她听合唱时就明白了，哪些声音来自屋里，哪些是旧带子上的。她问自己头一回到社区礼堂录音时，他能不能来帮个忙。'],
              ['Fan went with her on a Thursday. She wanted to close a window against the noise from the yard. He asked her to listen once first. When a ball struck the wall in the gap between two verses, she left the window as it was.', '一个星期四，范师傅跟她去了。她嫌院里吵，想关窗。他请她先听一遍。两段歌词之间，有只球砰地撞上了墙，她就让窗户那么开着。'],
            ],
            [
              ['The woman brought the radio back after Fan fixed it. While he had it open, she had heard the rest of the callers at a neighbour’s house. Now she wanted him to hear the programme her brother made on Sunday mornings for the hospital.', '收音机修好后，那位女人又把它带来了。范师傅拆开机子修理时，她是在邻居家听完剩下几通电话的。这回她想请他听听自己弟弟周日早上给医院做的节目。'],
              ['They listened at the counter the next Sunday. When a door rattled on the hospital programme, she asked what he would do about it. Fan put down his screwdriver and waited to hear whether her brother would say who was coming in.', '下个星期日，他们就在柜台边听。医院的节目里有扇门一阵响，她问他遇到这种情况会怎么办。范师傅放下螺丝刀，等着听她弟弟会不会说是谁进来了。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Follow the running order to the little theatre', '带着节目单去小剧场'],
        consequence: ['Recover the introduction Mei had prepared and find out where the empty chair went.', '找回梅姨准备的开场白，也弄清那把空椅子去了哪儿。'],
      },
      chapter: {
        title: ['The Chair Between Two Doors', '两道门之间的椅子'],
        text: [
          ['The theatre manager, Rose, was on a ladder adjusting the hall lights. She asked you to hold the bottom and rummaged in her apron for a pencil. “We lent the station a chair and two microphones,” she said. “You can have your aunt’s introduction as soon as you tell me whether that light hits the side door.” You crossed to the door and laid your fingers where the beam ended. The handle was lit. Rose came down, rubbing a knee.', '剧场经理罗姐站在梯子上调厅里的灯，叫你扶住梯脚，自己在围裙里摸铅笔。“广播站那晚借了我们一把椅子、两支话筒。你姨妈的开场白可以拿去，你先看看这盏灯照不照得着侧门。”你走到门口，手指伸到光束的尽头。门把手亮着。罗姐爬下来，揉了揉膝盖。'],
          ['In her cupboard hung a running order with different colours for the radio room and the stage. In blue, beside the song title, Mei had written JIAN, SIDE DOOR, and a line introducing him as the person who had carried her guitar to her first lesson. At nine the theatre’s stagehand had come back for the chair. He had locked the shared side door behind him and gone. Mei was still waiting in the radio room. The stagehand had left her his own stool without telling her, and she had spent the evening assuming Jian’s chair was still beside the other door.', '柜子里挂着当晚的节目流程，广播间和舞台用两种颜色标着。歌名旁边，梅姨用蓝笔写了“建，侧门”，还有一句介绍，说自己头回学吉他，是他帮忙把琴背过去的。九点，剧场的杂工回来取椅子，走时锁上了两边共用的侧门。梅姨还在广播间等。杂工把自己的凳子留给她，却没告诉她，她那晚一直以为留给建舅的椅子还摆在另一道门边。'],
          ['Rose took the old headset off a peg. She had been there and could describe the mix-up in her own words. A girl rehearsing on stage had just been practising how to read a line into a microphone; with Mei’s permission she could read the words on the programme as her aunt had intended them to be heard. As you looked down at the blue note, the girl asked Rose whether a person could leave a door open two inches and still call it open. Rose asked her to show them.', '罗姐从挂钩上取下旧耳麦。那天她在场，可以自己讲讲是怎么弄岔的。台上排练的女孩刚练过对着话筒念台词；只要梅姨同意，她也能照梅姨原先的意思，把节目单上的那句话念给大家听。你低头看蓝笔字，女孩正问罗姐，门只开两寸，还能不能说是开着。罗姐让她开给大家看看。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Bring Rose in to describe the chair and the side door', '请罗姐来讲那把椅子和那道侧门'],
            consequence: ['Mei and Jian hear how a routine collection crossed their plans.', '梅姨和建舅听见，那次照常取椅子怎么打乱了两个人的约定。'],
          },
          hearing: [
            ['Rose had brought the headset, which only worked in one ear. She used it to show where she had stood when the stagehand took back the chair. “I thought he was saving the next person a job,” she said. “Then you must have heard the latch,” said Mei. Rose nodded and moved the headset aside. “I heard it twice. I went back and checked it myself.”', '罗姐带来了那副只响一只耳朵的耳麦，借它比出杂工来取椅子时自己站在哪里。“我还当他把活儿做在前头，省得下个人再来一趟。”罗姐说。“那你一定听见门闩响了。”梅姨说。罗姐点点头，把耳麦拨到一边。“响了两回。我自己也回去查过一遍。”'],
            ['Jian put his letter down on the arm of his chair. “It opened from the inside,” he said. He had been turning that thought over all afternoon. Mei asked if he had knocked. He looked at Rose instead of answering. She told him how far the radio room was from the door. He drew a breath and finally said yes. Mei moved her own chair nearer so she could hear what he said next.', '建舅把信放在椅子扶手上。“那门从里面能打开。”这话他琢磨了一个下午。梅姨问他敲没敲门。他没答，转头看着罗姐。罗姐告诉他广播间离门有多远。他吸了口气，终于说敲了。梅姨把椅子朝他挪近些，好听清后面的话。'],
          ],
          proceed: {
            label: ['Give Rose the opening minute to tell the story', '把开头一分钟交给罗姐讲那一段'],
            consequence: ['There is a place in the programme for the person who heard the door lock.', '节目里会有一段，由当年亲耳听见锁门的人来讲。'],
          },
          decisionLead: ['Rose went to check the side door before Ben went back behind the glass. Mei followed her and stood where Jian had stood. She knocked, and you stayed in the studio to see whether you could hear her. Ben had to lift one side of his headphones. When the two women came back, Mei asked Rose to include that distance in her account. “I kept thinking I’d have heard him,” she said.', '小本回控制室前，罗姐去看了看侧门。梅姨跟着过去，站到建舅当年站的地方敲了敲。你留在直播间里，试试看听不听得到。小本得把一边耳机抬起来才听见。两人回来后，梅姨请罗姐讲到那扇门时，也说说门离直播间有多远。“我老觉得，他要是敲了，我准能听见。”'],
          aftermath: ['Rose wrote “open for arrivals” above the end time on the theatre’s running orders. At the next evening show she stayed at the door herself. Two people arrived after the time on their tickets. She showed them the seats she had held at the end of the row.', '罗姐在剧场流程单的结束时间上方补了一句“给迟到的人留门”。下一回晚场，她亲自守在门口。有两个人过了票上的时间才到，她指给他们看，排尾还留着两个位子。'],
          outcomes: [
            [
              ['Someone who had heard Rose describe the latch asked her which chair the stagehand had carried back. After Jian’s answer on air, the listener had pictured him arriving with a guitar. Rose showed her where a man with a case could stand and still let the door swing.', '有人听完罗姐讲门闩的事，来问杂工拿走的是哪把椅子。听了建舅在节目里的回答，那人总想象他拎着琴赶来的模样。罗姐指给她看，拎着琴盒的人站在哪儿，门还能照常打开。'],
              ['Rose found the print she had used for the display and marked that spot on a spare copy. A stagehand pinned the copy to the board where they signed out the theatre’s equipment. He started writing the return time next to each item.', '罗姐找出做展览用的照片，在多印的一张上标了那个位置。一个杂工把它钉在剧场设备借用登记的板子上，随后开始在每件东西旁边写明几点归还。'],
            ],
            [
              ['When Mei and Jian came for the rehearsal Rose had offered them, she asked two of the stagehands who had heard her introduction to sit out in the hall. One could see Mei give Jian the cue. The other could see only the back of the spare chair.', '梅姨和建舅应罗姐的邀来排练时，她叫两个听过自己开场白的杂工坐到台下。一个看得见梅姨给建舅示意，另一个只看得见空椅子的椅背。'],
              ['Rose shifted the chair before the group ran its first scene. The girl on the step came in to tell her that the change had blocked the way to the wings. Rose handed her the pencil and asked her to mark a place that worked for both.', '大家排第一场前，罗姐挪了挪椅子。台阶上的女孩走进来，说这下通往侧台的路被挡住了。罗姐把铅笔递给她，请她找一个两边都方便的位置，做个记号。'],
            ],
            [
              ['The woman who read her verse on the air came to ask Rose where the costumes had been put away. She had heard about the locked door in Rose’s introduction and wanted to know if there was a certain way to come in. Rose took her round to the costume room herself.', '在节目里念过一段词的女人来问罗姐，戏服都收在哪儿。她在开场听罗姐讲过锁门的事，就问进来是不是得走哪道门。罗姐亲自绕路带她去了戏服间。'],
              ['The woman still knew how to hem a skirt. At the next rehearsal Rose found her fitting one for a singer who had come straight from work. From the hall a voice called for a chair, and Rose asked how long they would need it.', '那女人还会缝裙边。下一回排练，罗姐看见她正给一位刚下工赶来的歌手量裙长。厅里有人喊着要把椅子，罗姐先问了句要用多久。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Ask the young actor to read the blue introduction', '请小演员读出蓝笔写下的开场白'],
            consequence: ['The line Mei prepared reaches Jian in a new voice. Their talk about the door stays in the room.', '梅姨准备的话会借另一个人的声音传给建舅，那扇门的事留在屋里说。'],
          },
          hearing: [
            ['The girl put the running order on a music stand. Ben asked her to wait for his hand. “Here’s my brother Jian,” she read when he gave the sign. “He carried my guitar to my first lesson.” She took a breath and read, “I carried it home,” the last words Mei had squeezed between two printed lines. Jian laughed so suddenly that she had to stop.', '女孩把流程单搁到谱架上。小本让她等手势。“这是我弟弟建，”看见手势，她念道，“我第一次去学琴，是他帮我背过去的。”她换了口气，又念出梅姨挤在两行印刷字中间的最后一句：“回家才是我自己背的。”建舅一下子笑出声，女孩只好停下来。'],
            ['“The teacher gave her three books to put in the case,” Jian explained. “I feared for my life,” Mei said. The girl asked if that part was on the page. Mei looked at her old writing. “Leave the letter as it is,” she said. Then she turned so that only Jian could see where she pointed to the words SIDE DOOR.', '“老师给了她三本书，都塞在琴盒里。”建舅解释。“我当时觉得命都要没了。”梅姨说。女孩问这一段纸上有没有。梅姨看看自己的旧字。“原来怎么写就怎么念吧。”她转了个身，手指点在“侧门”两个字上，只有建舅看得见。'],
          ],
          proceed: {
            label: ['Keep the original words in the new reading', '按原来的字句保留这次朗读'],
            consequence: ['Listeners hear Mei’s first introduction as it was written, including the last handwritten line.', '听众会照原样听到当年写下的开场白，连末尾手写补上的一句也在。'],
          },
          decisionLead: ['The young actor asked whether Ben wanted her to read anything after the laugh. Mei took back the running order. She folded it so the note about the door sat behind the introduction, then went to Jian and spoke too low for the microphone to pick up. The girl left her script on the stand and carried the second chair over when Jian pointed to a spot beside Mei.', '女孩问小本，大家笑完后还要不要接着念。梅姨拿回流程单，折了一下，把侧门的备注折到开场白背后。她走到建舅身边，说得很轻，话筒收不进去。女孩把台词留在谱架上，见建舅指了指梅姨身边，就把第二把椅子搬了过去。'],
          aftermath: ['The girl took the running order back to the theatre with permission to display it. She made herself a small copy for rehearsals. At the first full run her turn came after a longer speech, and she remembered to leave enough time for the laugh.', '女孩征得同意，把流程单带回剧场展出，还给自己留了张小复印件排练时用。第一次从头排到尾，轮到她之前有一段长台词。她记得开口前留一点时间，让底下的人笑完。'],
          outcomes: [
            [
              ['A boy at the display asked the young actor if Jian’s reply to the old tape had been written down too. She found her small copy and showed him where her part stopped. He wanted to know who had told Jian when to speak. She said she had been watching him to find out the same thing.', '有个男孩在展柜前问小演员，建舅回答旧磁带的话，是不是也写好了。她找出自己的小抄本，指给他看自己念到哪儿就停了。他想知道是谁叫建舅开口的。她说自己当时也在看建舅，想弄明白这件事。'],
              ['The boy came back with a page he had written for his sister. He read his part aloud and left the bottom for her. The girl found him a second pencil before she went onstage.', '男孩后来带着给姐姐写的一页纸回来了。他念出自己写的那段，把底下留给姐姐。女孩上台前，给他又找了一支铅笔。'],
            ],
            [
              ['After hearing the reading and the duet, Mei’s old guitar teacher sent a note to the theatre. She remembered giving out the three books and asked to hear the girl read that part again. The girl asked Mei to sit in while she tried.', '听完朗读和合唱，梅姨从前的吉他老师给剧场递了张条子。她还记得自己发过那三本书，想再听女孩念一回。女孩请梅姨坐在旁边，听自己试读。'],
              ['The teacher brought a book thin enough to send home in the girl’s bag. At the next rehearsal the girl opened it to a song with only two chords. She asked Jian to show her where to put her left hand.', '老师带来一本薄薄的书，女孩的书包就装得下。下回排练，她翻到一首只有两个和弦的歌，问建舅左手该按在哪儿。'],
            ],
            [
              ['The caller with the red scarf brought it to the theatre and asked for the girl who had read the blue lines on the radio. She wanted her to read a note aloud at the next rehearsal in case the owner was there. The girl asked her how she wanted to be introduced.', '打电话找红围巾主人的女人把围巾带到了剧场，来找在广播里念过蓝字开场白的女孩。她想请女孩下回排练时替她念张条子，说不定主人就在场。女孩问她，开头想让人怎么介绍她。'],
              ['The woman took back the note and added her own name. At rehearsal the girl read it and set the scarf beside the woman’s coat, where someone could come and speak to her even after the hall lights went down.', '女人把条子拿回去，加上了自己的名字。排练时，女孩把条子读完，将围巾搁在女人的外套旁。这样即使厅里熄了灯，有人也能过去找她说话。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Look for the missing tune at the bakery', '到面包房寻找丢失的曲调'],
        consequence: ['Ask the people who used to hear Jian practise how his answer went.', '请从前听建舅练琴的人回想接唱的那一句。'],
      },
      chapter: {
        title: ['Before the First Bread Is Ready', '头炉面包出炉之前'],
        text: [
          ['The bakery kept a stool under the counter where drivers used to sit before dawn. Mrs. Ma slid it out with her foot while she counted change. You gave her the programme. She read it from the bottom up, looking for Jian’s name. “We heard him find his part,” she said. “Mei’s was finished already. He’d sing his answer every morning for a week, then change a word while we were trying to eat.”', '面包房柜台底下还收着一只凳子，从前司机们天没亮就坐在那里。马婶数着找给客人的钱，用脚把凳子勾了出来。你把节目单递给她。她从下往上找建舅的名字。“我们是听着他把自己的那句一点一点唱出来的。”她说，“梅的早写好了。他那句天天一早唱一遍，唱了一个星期，等我们端起碗，又改掉一个字。”'],
          ['Mrs. Ma tried the answer while she turned a tray. “I am halfway up the street.” A baker at the back gave the next note to her. Her daughter interrupted from the sink. “No, he settled on ‘I’m still halfway up the street.’ You have to fit ‘still’ in.” She put her hands on a towel and sang it the way she remembered. The note rose on “halfway” and dropped to meet the first tune. The tray reached the rack just as everybody stopped to listen.', '马婶边转烤盘边试唱：“我已走到半条街。”后头有个面包师接了下一个音。水槽前她女儿插了一句：“最后定的是‘我还在半条街外’，得把‘还’唱进去。”她在毛巾上擦了手，照记忆唱了一遍。“半条街”那几个字先起来，又落下来接上前面的调子。大家停下来听的时候，烤盘刚好推到架上。'],
          ['Nobody had written the notes down. The daughter could sing the answer on her own, with the words where she remembered them. The morning crew preferred to hum it together the way they had when work started early and customers were still asleep upstairs. They needed one more person for the low note. Mrs. Ma set an unsold roll in front of you and said you could eat while you decided.', '谁都没把谱记下来。马婶的女儿可以独唱，词就照自己记得的来。早班的人更愿意一块儿哼，跟从前一样，楼上的客人还睡着，他们已经开了工。有个低音还少一个人。马婶给你摆了个没卖完的小面包，说可以边吃边拿主意。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Record the daughter singing the words she remembers', '录下马婶女儿记得的那句唱词'],
            consequence: ['A clear voice brings back the word “still.” She will be named on the show with her permission.', '一人独唱能把“还”字唱清楚，节目会征得她同意后报出她的名字。'],
          },
          hearing: [
            ['Ben played the recording from the bakery. Mei was reaching for her tea when the word “still” came on the rising note. She stopped halfway. “I thought he was going to change that again.” Jian, who had just hung his coat by the door, said, “I did change it. I changed it back before I got on the bus.”', '小本放出面包房的录音。梅姨正伸手去端茶，那个“还”在往上走的音里唱了出来，她的手停在半空。“我以为你还要改。”“是改了。”建舅刚把外套挂在门边，“上车前我又改了回来。”'],
            ['The baker’s daughter had come along to hear how it sounded. She asked whether the word lasted as long as it had in those days. Jian tried it with one hand pressed to the back of a chair. The two voices met on the same note. Mei moved the tea away from the sheets of music while Ben asked the daughter how she wanted her name read.', '马婶的女儿也来了，想听听录出来的效果。她问那个字拖得跟当年一样长吗。建舅一手按着椅背，试唱了一遍。两个声音碰在同一个音上。梅姨把茶从谱纸旁挪开，小本问马婶的女儿，节目里该怎么念她的名字。'],
          ],
          proceed: {
            label: ['Credit the singer and use her recording as the introduction’s last line', '报出歌手名字，用她唱的那句收住开场'],
            consequence: ['Her remembered words return to the song, with her name attached to the recording.', '她记住的词回到歌里，这段录音会署上她的名字。'],
          },
          decisionLead: ['The baker’s daughter took an order slip out of her apron and wrote the line for Jian. He reached for it when she started to write his name at the top. “Put yours beside it,” he said. “I’d forgotten where that note went until I heard you.” He laid the slip between himself and Mei, close enough for both to read if they took it up again.', '马婶的女儿从围裙里摸出一张订货单，把那句词抄给建舅。她刚要在最上面写他的名字，建舅就伸过手去。“把你的也写在旁边，”他说，“我都忘了那个音怎么走了，听你唱才想起来。”他把纸搁在自己和梅姨中间，真要再唱，两个人都看得见。'],
          aftermath: ['Jian added the notes to the order slip the baker’s daughter had signed. He brought it back and she pinned it beside the flour orders. On a morning when the first bread rose slowly, they had time to sing it through twice.', '建舅在马婶女儿签过名的订货单上添好谱，又带回面包房。她把纸钉在面粉订单旁。有天一早头炉面团发得慢，两人有工夫从头到尾唱了两遍。'],
          outcomes: [
            [
              ['A listener came to the bakery looking for the daughter by the name Ben had read. He had heard her sing the answer in the introduction and had expected Jian to sing it into the gap on the tape. He asked her to write the words out for him.', '有位听众照小本在节目里报出的名字，找到面包房来找马婶的女儿。他听见开场时她唱的那一句，本来还等着建舅接着磁带上的空拍唱。他请她把词给他写下来。'],
              ['She tore a clean slip from the pad and wrote the whole line. At the door he looked back to ask whether he could sing it at home. She told him he would need somebody to give him the first line.', '她从本子上撕下一张干净的订单纸，把整句写了出来。那人到门口又回头问，能不能回家唱。她说，他得先找个人给他唱头一句。'],
            ],
            [
              ['A woman from the late shift recognised the daughter’s note when Jian reached it in the duet. The next morning she asked the daughter to sing it slowly enough for her to copy. They tried it once beside the cooling racks.', '晚班有个女人听建舅合唱时唱到那个音，就认出是马婶女儿唱过的。第二天一早，她请马婶的女儿唱慢一点，好让自己跟上。两人在晾面包的架子旁试了一遍。'],
              ['The woman found she could reach it more easily with an empty tray than with a full one. They agreed to practise at the end of her shift. When the daughter stayed late to close up, there were two voices by the racks instead of the usual scrape of trays.', '她发现手里端着空盘时，比端满盘更容易唱到那个音。两人约好等晚班下工时练。马婶的女儿留下来晚点关门，那天架子旁边是两个人的歌声，平时这时候只听得见烤盘擦过架子。'],
            ],
            [
              ['The daughter heard Jian stop over a word after the broadcast and went home with a different ending to the line in her head. At work she wrote both versions on the back of a flour delivery slip. When he came in, she asked which one he would sing next time.', '节目结束后，马婶的女儿听见建舅在一个字上卡住了。回家的路上，她想到了这句的另一种收法。上工时，她把两种唱词都写在一张面粉送货单的背面。建舅进来时，她问他下回想唱哪一种。'],
              ['Jian asked her which version she wanted to keep for herself. She circled the new one. On her next day off, he held the slip for her while she tried singing it to Mei across the kitchen table.', '建舅问她自己想留下哪一种。她圈了新写的那句。下回休息时，她隔着饭桌试着唱给梅姨听，建舅就替她举着那张纸。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Hum the answer with the bakery’s morning crew', '和面包房的早班一起哼出接句'],
            consequence: ['The voices share credit as a group. The words stay open for Mei and Jian to settle.', '这段声音以早班集体的名义播出，词怎么唱，由梅姨和建舅自己定。'],
          },
          hearing: [
            ['The bakery clip began with the scrape of the stool. Four voices came in at different moments. You heard Mrs. Ma laugh when you found the low note. Mei put both hands on the table and listened until the last person had finished humming. “That’s how it used to sound from the street,” she said. At the door Jian set the bakery bag he had brought on the floor.', '面包房录音一开头，是凳脚擦过地面的声音。四个人先后进来。你找到低音时，还听见马婶笑了。梅姨两手按着桌子，一直听到最后一个人哼完。“从街上经过时，听到的就是这个声儿。”她说。门边，建舅把带来的面包袋放到地上。'],
            ['He took the seat next to Mei and hummed the answer low enough for her to hear against the speakers. She tried her line. He came in early. They waited for the recording to finish and tried again. This time Jian looked up before he began. Ben crossed out the space for a soloist’s name and wrote the name of the bakery.', '他挨着梅姨坐下，把接的那句哼得很轻，梅姨正好能隔着音箱声听见。她试唱自己那句，建舅进早了。两人等录音放完，又试了一回。这次建舅先抬头看了看。小本划掉给独唱者姓名留的格子，填上面包房的名字。'],
          ],
          proceed: {
            label: ['Use the crew’s humming and name them together', '用早班的合哼，报集体名字'],
            consequence: ['Listeners get the tune as the crew remembers it, without choosing a version of the words in advance.', '听众先听早班记得的曲调，歌词用哪一版可以留到后面再定。'],
          },
          decisionLead: ['Ben wanted to know whether to put words under the bakery clip on his running sheet. Jian shook his head and slid him an empty sleeve for the recording. Mei wrote the bakery’s name across it. Then she drew two short marks on her own sheet where she had waited on the old tape. Jian borrowed her pencil and put it where they could both reach it.', '小本问，要不要在节目单上给面包房的哼唱配上词。建舅摇摇头，把一个空的带套推给他。梅姨在带套上写下了面包房的名字，又在自己的谱上画了两道短线，标出旧带子里她等过的地方。建舅借过她的铅笔，用完把它搁在两个人都够得着的地方。'],
          aftermath: ['Mrs. Ma asked for a copy to play before the bakery opened. The early drivers began humming along. She kept a fourth stool out by the counter, and people who had always taken their rolls to the bus found somewhere to sit for a minute.', '马婶要了一份录音，打算每天开门前放。赶早班的司机也跟着哼起来。她在柜台旁多摆出第四只凳子，从前总拿上面包就回车里的人，如今也能坐着歇一分钟。'],
          outcomes: [
            [
              ['A driver came in early with a tune he had heard under the opening hum. He thought the low voice might have been singing a different note. After Jian’s spoken reply on the air, he said, he had kept humming it and found himself ending a little lower every time.', '一个司机提早来了，哼的是从开场合哼里听出来的一段调子。他觉得底下那个低声部唱的也许是另一个音。他说，听完建舅在广播里的回答，他还在哼，结果每次唱到末尾都比上一次低一点。'],
              ['Mrs. Ma asked him to sit down and show her. She tried following him while you kept your own note. For the first time the morning crew finished with the two sounds side by side. They tried it again while his coffee cooled.', '马婶请他坐下来哼给她听。她试着跟他走，你还哼自己那个音。早班的人头一回收在两个并排的音上。他的咖啡还没凉，大家又试了一遍。'],
            ],
            [
              ['One of the bakers had heard the crew’s hum on the radio and then tried to sing along when Jian sang the words. He came in too early both times. At the next Saturday gathering he asked Mei to show him how she knew when to wait.', '有位面包师在收音机里听见早班的合哼，后来建舅唱词时，他也跟着唱。两回都开口开早了。下次周六大家聚在一起时，他请梅姨教他怎么知道什么时候该等。'],
              ['She set him a chair facing Jian and asked him to count off the first bar. He dusted his hands and did it with his fingers. When the morning crew saw his hand go down before he sang, they waited with him.', '她给他摆了把椅子，正对着建舅，请他先数头一小节。他拍掉手上的面粉，用手指打拍子。早班的人看见他开口前先把手放下来，就跟着他一块儿等。'],
            ],
            [
              ['The boy at the corner table had heard the bakery’s humming before he rang the station. He told Mrs. Ma nobody at home could agree what the words were. She gave him a pencil and said there was plenty of room on the white paper his roll had come in.', '坐角落的男孩是听到面包房的合哼以后，才往广播站打电话的。他告诉马婶，家里谁也说不准词是什么。马婶给他一支铅笔，说裹面包的白纸上有的是地方。'],
              ['He wrote a line about his brother running to catch up. His brother crossed out one word and wrote another. Mrs. Ma tried both versions in a low voice while she swept around their table.', '他写了一句，说弟弟一路跑着追他。弟弟划掉一个字，又换了一个。马婶扫到他们桌子底下时，低声把两个版本都试着哼了一遍。'],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ['Sound Check', '开播前试音'],
  decision: {
    title: ['Six Minutes to Fill', '留出来的六分钟'],
    text: [
      ['At a quarter to eight, you and Ben had the introduction ready. The six-minute space behind it was still empty. Mei turned the cassette over in her hand. Jian read the short letter again. “I can sing this evening,” he said. His heel struck the chair twice, and he put both feet flat on the floor. Mei said she could too. She was still deciding whether she wanted anyone outside the room to hear her do it.', '差一刻八点，你和小本把开场备好了，后面的六分钟还空着。梅姨把磁带翻过来，又翻过去。建舅重看了一遍那封短信。“今晚我能唱。”他说。脚跟碰了两下椅腿，他索性把两只脚都踩平。梅姨说她也能唱。至于屋外的人要不要听见，她还在想。'],
      ['The cassette could go out as Mei had made it, and Jian could send a spoken reply from the chair he had missed. Or they could sing the whole song live, after a single run at it with the microphones off. Ben looked down at the list of people who had called to ask for the last show. Six minutes would also let some of them tell the town what they had always meant to put on the radio. Mei and Jian could save the song until the room was off the air.', '磁带可以按梅姨当年录的样子播出，建舅就坐在那把迟到了十八年的椅子上，说几句回话。也可以关着话筒只合一遍，然后两个人完整唱一回直播。小本低头看了看点名要听最后一期的来电名单。六分钟还够请其中几个人讲讲一直想在广播上说的话。歌可以等停播后，再由梅姨和建舅在这间屋里唱。'],
      ['“I gave you the letter to deliver,” Mei said to you. “You’ve brought something back as well.” Jian put two cups on the table and braced the short leg with his shoe. Behind the glass Ben fitted a pair of headphones over one ear. He could see the three of you, and the hand he was holding up meant he was ready for whichever version you took him.', '“我给你一封信，请你送出去。”梅姨对你说，“你还带了些东西回来。”建舅在桌上搁下两只杯子，用鞋抵住那条短桌腿。玻璃那头，小本把耳机扣在一只耳朵上。他看得见你们三个，举着一只手，等着接你递过去的安排，哪一种都行。'],
    ],
  },
  resolutions: [
    {
      label: ['Play the original tape and let Jian answer in his speaking voice', '播原磁带，请建舅开口回话'],
      consequence: ['The town hears Mei as she sounded eighteen years ago. The tune keeps the space she left for him.', '镇上的人会听见十八年前的梅姨，曲子里给建舅留的那一段仍旧空着。'],
    },
    {
      label: ['Put both chairs at the microphones for a live duet', '把两把椅子拉到话筒前，现场合唱'],
      consequence: ['They finish the song on the air. With time for a single rehearsal, they will have to listen closely to each other.', '两人会在直播里唱完这首歌。只有一次合练的时间，上了节目得仔细听对方。'],
    },
    {
      label: ['Give the six minutes to callers and sing after the show', '把六分钟交给来电听众，播完再唱'],
      consequence: ['Listeners use the final slot for their own messages. The complete song belongs to the people in the room.', '最后一段由听众说想说的话，完整的歌只唱给屋里的人听。'],
    },
  ],
  endings: [
    [
      {
        title: ['Two Minutes and a Lifetime', '那两分钟'],
        text: [
          ['When the empty beats on Mei’s tape went out, Jian sat with the old route card face down on his knees. Ben lifted a finger. Jian had planned to start by explaining the extra trips. What he said into the microphone was that his sister had waited an hour, and that in return he had made her wait eighteen years to hear him say he had come. “Two minutes late,” he added. The red light stayed on long enough for Mei’s laugh to go out as well.', '梅姨磁带上的空拍播出去时，建舅坐在话筒前，旧路单反扣在膝头。小本抬起一根手指。建舅本来打算从多跑的那两趟讲起，对着话筒说出的却是，姐姐当年等了一个钟头，而他害她又等了十八年，才听见他说自己来过。“迟到两分钟。”他又补了一句。红灯还亮着，连梅姨的笑也播了出去。'],
          ['After the show they took the late bus from the station. A woman in the first row slid her shopping over so that they could sit together. It was a different bus from the one Jian had driven that afternoon. Mei pressed the bell one stop too early and began to apologise. Jian told her they could walk the extra block. She had one of the two cups wrapped in a towel in her bag. They could take it to his place and see whether he had a second.', '节目一完，他们从广播站坐了末班公交。前排一位女人把买的东西往旁边一挪，腾出两个并排的位子。这辆车和建舅下午开的不是同一辆。梅姨早按了一站铃，正要跟人道歉，建舅说他们可以多走一个街口。她袋里用毛巾包着那两只杯子中的一只。他们可以带到他家去，看看他家还有没有另一只。'],
          ['A week later you saw the route card in the station’s window display. Below the printed arrival time Jian had written the time he remembered. Mei had drawn a narrow box around both numbers, with just enough space left for a person to read them separately.', '一周后，你在广播站的橱窗展里看到了那张路单。印好的到站时间下面，建舅写上了自己记得的时间。梅姨画了个窄框，把两个数字都圈进去，中间刚够留点空，让人能分开读。'],
        ],
      },
      {
        title: ['Wait for His Bell', '等他打铃'],
        text: [
          ['In their one rehearsal they both came in at once. Ben spread his hands behind the glass. Jian picked up the pencil that had been rolling against the cup and tapped twice, his signal at an old end-of-line stop where he used to run back for tea. Mei looked over. “Do that before you start,” she said, leaving him all the time it took to lift his head.', '唯一一遍合练，两个人撞在一起开了口。小本在玻璃后摊开双手。铅笔正顺着斜桌面滚到杯边，建舅捡起来敲了两下。从前到一个老终点站，他常跑回去端杯茶，那两下是他留的信号。梅姨转过头。“开口前先敲这个。”她说，等他自己抬起头来。'],
          ['During the broadcast the first tap came through, and then the second. Mei held the door in the song wide enough for the pause he needed. Jian sang back that he was still halfway up the street. On the final note one of the cups shook against the table. Neither of them let go until it had settled. Ben left the little knock in the finished recording.', '直播时，先听见第一下，又听见第二下。梅姨把歌里的门敞着，留够他开口前那点停顿。建舅接唱说，自己还在半条街外。最后一个音上，有只杯子在桌上轻轻一抖。两人都等它安稳下来，才把声音收住。小本在最后的录音里留了那一声轻碰。'],
          ['The next Saturday Jian took his guitar on the early bus. Mei was waiting when he turned into her stop, holding the written tune and a plastic bag with their breakfast in it. He opened the door, and she waited while he finished saying the name of the stop before she stepped up.', '下一个星期六，建舅带着吉他上了早班车。开到梅姨那站，她已经等在那儿，手里拿着写好的谱和装着两人早饭的塑料袋。他打开车门，她等他把站名报完了，才迈上台阶。'],
        ],
      },
      {
        title: ['The Last Stop on Air', '电波里的最后一站'],
        text: [
          ['A caller told Ben that on his first day in town the driver had let him stay on past the last stop until he worked out where he was sleeping. The driver had shared half his orange. From his chair beside the microphone Jian rolled the orange he had saved across the table to Mei. Another caller wanted to thank the passenger who had held a window shut in winter. Both calls had lasted under a minute. Ben found space for one more.', '有位听众告诉小本，他初到镇上那天，坐到终点还不知道晚上睡哪儿。司机让他留在车上慢慢想，还分了他半个橘子。话筒旁，建舅把自己留的橘子沿着桌面滚给梅姨。又有一位听众打来电话，想谢谢冬天曾帮他摁住关不严的车窗的乘客。两通电话各不到一分钟。小本看了眼表，还能接一个。'],
          ['After the sign-off a bus drew up by the window, and its lights swept over the empty sign above the door. Jian waited for the engine to go quiet before he counted them in. Mei sang her line to the room. He came back with his answer. When they tried it the second time, she stopped to ask about a word, and he leaned across the table to sing it to her slowly.', '节目结束后，有辆公交停在窗外，车灯扫过门楣上卸了字的招牌。建舅等发动机静下来，才数拍开唱。梅姨把自己那句唱给屋里的人听，他接了自己的词。唱第二遍时，她停下来问了一个字，他隔着桌子探过身，放慢了唱给她听。'],
          ['Days later you heard their tune on a bus near the old depot. Jian was off duty, sitting a few seats ahead of you with Mei. The large front window was showing them a street they had both passed that morning. Neither saw you until the bell rang.', '过了几天，你在旧车场附近坐公交，又听见那段调子。建舅不当班，和梅姨坐在前面几排。宽宽的前窗映着两人当早都走过的那条街。直到下车铃响，他们才发现你也在。'],
        ],
      },
    ],
    [
      {
        title: ['A Voice Across the Gap', '接过空拍的声音'],
        text: [
          ['Fan set a finger on the volume control as the tape began. The old chair creaked through the speakers. When the empty bar came, he lifted both hands clear of the board and left it at the same level. Jian said he had heard the dance record on the bus and spent years thinking Mei had chosen it. “I hoped you’d picked a sadder one,” he said. Fan leaned into his microphone. “You’ll have to take that up with me.” Mei asked how long was left. There was time to ask Fan for the name of the record.', '磁带一转，范师傅把一根手指搭到音量旋钮上。音箱里传出旧椅子的吱呀声。唱到空着的那小节，他双手离开台面，音量原样留着。建舅说自己在车上听到了舞曲，多年来一直以为是梅姨挑的。“我当时还想，你怎么不挑首伤感些的。”范师傅凑近话筒。“那你得来找我算账。”梅姨问还剩多久。时间够他们问问范师傅，那张唱片叫什么。'],
          ['On Monday Jian visited the repair shop to borrow it. Fan opened three cases before he found the right one. He and Jian carried it to Mei’s place and stayed long enough to play the other side. There was a slower tune there, which she knew from dance lessons at school. She took the needle back and showed them the place where she used to lose count.', '星期一，建舅到修理铺借唱片。范师傅开了三个盒子才找对。他和建舅把唱片带到梅姨家，又多坐了一阵，把另一面也放了。那一面有首慢曲，梅姨在学校学跳舞时听过。她把唱针拨回去，指给两人听自己从前在哪儿数着数着就乱了。'],
          ['Fan later copied the final show onto a plain tape for the old station archive. He wrote Mei’s singing on one line and Jian’s answer on the next. The two times were eighteen years apart, and both fitted on the label.', '后来范师傅把最后一期翻录到一盒素磁带上，留给广播站旧档案。他写了一行梅姨唱歌，又在下一行写建舅回话。两个时间隔了十八年，小小一张标签都写得下。'],
        ],
      },
      {
        title: ['The Sound of a Real Chair', '椅子真的会响'],
        text: [
          ['In rehearsal one of the chairs squeaked just like the chair on the tape. Ben reached for the microphone stand. Mei asked him to wait while she moved her weight. The sound stopped. Jian turned his chair so that he could see her face, and by the time Ben had finished adjusting the stand they were already working out which beat to breathe on.', '合练时，一把椅子吱呀一响，跟磁带上那把一模一样。小本伸手要调话筒架，梅姨请他等一等，自己换了个坐姿，响声就停了。建舅把椅子转了个角度，正好能看见她的脸。等小本调完架子，两个人已经在商量哪一拍换气。'],
          ['On air, in the middle of the song, the chair sounded again. You saw Fan’s finger go towards the switch and stop. Jian leaned forward for his line, and the squeak went with him. Mei kept her last note open until his reached it. Ben let the room fall quiet for a beat before he read out the time.', '直播唱到一半，椅子又响了。你看见范师傅的手指朝开关去了，到了半路停住。建舅为了接唱往前倾，椅响跟着他过去。梅姨把最后那个音留着，直到他的声音赶上来。小本让屋里静了一拍，才开口报时。'],
          ['Fan took the chair to his shop after they had emptied the station. On the following Saturday Mei found Jian sitting in it beside the counter, waiting while Fan repaired a radio. He asked her to try it. She put her full weight on it, then leaned forward as far as she had in the studio. Fan had tightened the joint. She drummed her fingers once on the seat while Jian looked for the place in his guitar part.', '广播站搬空后，范师傅把那把椅子拿回铺里。下一个周六，梅姨看见建舅正坐在柜台旁那把椅子上，等着范师傅修收音机。建舅请她试试。她实实在在坐下去，又像在直播间里那样往前倾。范师傅已经把松动的榫接收紧了。建舅在吉他谱上找位置，她用手指在椅面上敲了一下。'],
        ],
      },
      {
        title: ['Other Messages Still Waiting', '还有几句话等着说'],
        text: [
          ['A woman called to ask Fan if he remembered announcing the hill route. She had been sent to cover a shop shift at short notice and had reached the shop before closing because of his directions. She gave her name and said, “I have been meaning to thank the man on the radio.” Fan took a breath. “You’re speaking to him,” he said. In the time left, two callers left messages for neighbours they had last seen at the old station Christmas party.', '一位女人打电话问，范师傅还记不记得自己报过绕山的线路。她那天临时替人看店，靠他报的路才在打烊前赶到店门口。她报了名字，又说：“我一直想谢谢收音机里那个人。”范师傅吸了口气。“接你电话的就是他。”他说。剩下的时间里，又有两个听众给邻居留言，两人都从广播站以前的圣诞聚会以后就没见过对方了。'],
          ['When Ben closed the channel, he pressed stop on the recorder and raised both hands. Jian fitted the old guitar against his knee. “You’ll hear the chair,” he told Mei. She answered by leaning left until her own chair gave a louder sound. The first line was quiet enough that you had to stop closing a box of cables to hear the second.', '小本关掉频道，按停录音机，把双手举起来。建舅把旧吉他贴到膝头。“你会听见椅子响。”他跟梅姨说。她朝左一歪，自己那把椅子响得更大，权当作答。第一句唱得很轻，你手里正关一盒线，只好停下，才听见第二句。'],
          ['The woman wrote to the shop a few days later. Fan read her address and put the envelope where he kept paid bills. You passed the window that evening and saw both of the siblings inside, helping him lift a radio down to the floor so she could come and try it.', '几天后，那位女人寄了封信到修理铺。范师傅看过寄信地址，把信封放到收已付账单的地方。那晚你从橱窗外经过，看见姐弟俩都在里面，正帮他把一台收音机搬到地上，好让她来时能亲手试。'],
        ],
      },
    ],
    [
      {
        title: ['From the Side of the Stage', '从舞台侧面听见'],
        text: [
          ['Rose listened to the tape from the chair by the side door. When the empty beats came, she stayed where she was. Jian leaned into the microphone. “I did carry the guitar to that first lesson,” he said. “She carried it home with three books in it.” Mei laughed close enough to the microphone for the room to hear her take another breath. “You can help me with it tonight,” she said. You heard him set his cup down before he answered her.', '罗姐坐在侧门旁的椅子上听磁带。空出来的那几拍一到，她还坐在原处。建舅凑近话筒。“头一堂课是我帮她拿琴去的，”他说，“回来她自己背，琴盒里还多了三本书。”梅姨笑得离话筒很近，屋里的人都听见她又吸了口气。“今晚你可以帮我拿。”你听见建舅放下杯子，才开口答她。'],
          ['When the show was over, the two of them tried the side door from the theatre. The step was higher than they remembered. Mei moved aside for Jian to come through and he bumped the frame with the guitar case. “That’s how you carried it,” she said. He tried the case in his other hand and walked it all the way to the seat she had found for him.', '节目结束后，两个人去试着从小剧场走一次侧门。门槛比他们记得的高。梅姨侧身让建舅过，他的琴盒碰到了门框。“当初你也是这么背的。”她说。建舅换了一只手拿琴盒，一直拎到她给他找好的位子。'],
          ['At the theatre’s next show you saw a photograph of the two chairs by the door. The label explained the first broadcast in a few lines. Mei had brought the station’s tape down to the theatre herself. When she passed the display she stopped to turn the cassette so its handwritten side faced out.', '小剧场下次演出，你在门边看见一张照片，照的是那两把椅子。展签只用几行写了首播那晚的事。梅姨亲自把广播站的录音带送来。经过展柜，她停下来转了转磁带，把有手写字的那面朝向外头。'],
        ],
      },
      {
        title: ['Come In When I Look Up', '我一抬头你就唱'],
        text: [
          ['Jian asked where he should come in. Mei pointed to a line she had drawn on the introduction years ago. Then she covered it with her hand. “Watch me,” she said. Ben had the microphones ready in the two chairs by the side door. Through the wall you could hear the theatre closing a rehearsal. The girl who had been reading a part stayed to listen from the step.', '建舅问该从哪儿进。梅姨指着多年前在开场白上划的一道线，又用手把它盖住了。“看我。”她说。小本把两支话筒架在侧门边的椅子前。隔着墙听得见剧场排练收尾的动静。那个练朗读的女孩没走，坐在台阶上听。'],
          ['In the broadcast Mei looked up on the second beat. Jian was already sitting forward. His first note came out low, and Mei lowered the next one to answer it. They finished within a second of the time Ben had written down. From the step you heard one pair of hands begin to clap. Somebody in the theatre heard it and held the door so the rest could hear too.', '直播里，梅姨在第二拍抬头。建舅身子已经坐得往前了。他第一个音唱低了些，梅姨下一个音也降下来接他。唱完时跟小本写下来的时间只差一秒。台阶上先响起一个人的掌声。剧场里有人听见，把门撑住，让其他人也听一听。'],
          ['Before the chairs went back, Rose asked whether the two of them would open the next Saturday rehearsal. They walked across to see what she meant by the opening. Jian held the side door while Mei carried both sheets of music. On her way through she freed one hand to keep the door from swinging back against him.', '椅子搬回去以前，罗姐问他俩愿不愿意下次周六排练时先唱一段。他们走过去，想看看她说的开场是在哪儿。建舅扶住侧门，梅姨拿着两份谱进门，腾出一只手接住门，免得它弹回来撞到他。'],
        ],
      },
      {
        title: ['The Door Stays Open', '门还开着'],
        text: [
          ['The first caller wanted the person who had lent her a red scarf at a theatre show to know that she still had it. The second had once been dropped from the chorus and asked for a minute to read the verse she had learnt. Ben gave her the whole minute and used the studio clock to count it out. In the theatre Rose asked the girl on the step to leave the side door open. You heard her catch it lightly by the edge.', '第一位来电的人想告诉一个在剧场看戏时借过她红围巾的人，那条围巾她还收着。第二位从前被合唱队刷下来，想用一分钟念念当年背熟的那一段。小本把整整一分钟给了她，看着直播间的钟替她算。剧场那边，罗姐请坐台阶上的女孩把侧门留着。你听见女孩轻轻捏住了门边。'],
          ['After the broadcast Mei and Jian carried their chairs a few feet into the hall. Some people had stayed behind to put away costumes, and they settled along a row near the back when they heard the first line. Jian had to ask Mei to start from the beginning again. They sang it through once for that small row, whose members were still wearing work shorts or holding spare buttons in their hands.', '直播结束后，梅姨和建舅把各自的椅子搬进厅里几步。有人还留下收戏服，听见第一句，就到后面一排坐下。建舅得请梅姨从头再来一遍。两人给那一小排人把歌唱完。台下有人还穿着干活的短裤，有人手里还捏着几颗备用的纽扣。'],
          ['You saw the two of them at another rehearsal a month later, carrying a box of cups in through the same door. One of the chorus members gave you a programme with the cast’s names. There were two more names at the bottom, beside a request to help anybody arriving after eight find a seat.', '一个月后，你去看另一次排练，姐弟俩正抬着一箱杯子从同一道门进来。合唱队的一位成员递给你一张印着演员名字的节目单。最下面另添了两个人的名字，旁边写着，八点后到的观众可以找他们帮忙找座。'],
        ],
      },
    ],
    [
      {
        title: ['Still Halfway Up the Street', '还在半条街外'],
        text: [
          ['The bakery sounds gave way to Mei’s tape. At the two empty beats Jian turned his chair towards his sister. “Most mornings I was halfway up the street with something to eat for both of us,” he said. “I relied on you to see me coming.” He sat back. The microphone was close enough to catch Mei saying, “You could’ve rung.”', '面包房的声音过后，接上梅姨的磁带。空下来的两拍里，建舅把椅子转向姐姐。“从前我常走到半条街外，手里拎着咱俩的早饭，”他说，“我总指望你抬头就能看见我来。”他说完坐了回去。话筒够近，收进梅姨的一句：“你可以打电话呀。”'],
          ['On Saturday the two of them turned up at the bakery before the first tray. Jian had phoned to ask what time she wanted to meet. Mei said she had hung on to the phone after he put it down, trying to work out what they used to order. Mrs. Ma remembered. She put two plain rolls on a plate and gave them a knife to cut their own butter.', '星期六，头炉还没出，两人就到了面包房。建舅打过电话，问她想几点碰面。梅姨说他挂断以后，她还拿着听筒，想了半天当年总点什么。马婶倒记得。她拿盘子搁了两个原味小面包，给两人一把刀，让他们自己切黄油。'],
          ['By the time you got there, one roll was in pieces between them and the other was in a bag for you. Jian was listening while Mei told him about an afternoon, years back, when she’d walked up to the old depot and turned away at the fence. When the tray came out, he waited to ask how far she had got.', '你到时，一个面包已经掰开分在两人面前，另一个替你装进了袋。梅姨正在讲多年前一个下午，她一路走到旧车场，却在栏杆边又回了头。烤盘出炉时，建舅等她讲完，才问那天她到底走到了离门多近的地方。'],
        ],
      },
      {
        title: ['Room for One More Note', '还能加一个音'],
        text: [
          ['The minute before the red light came on, Mei asked Jian how long he wanted to hold the word “still.” He told her it would depend on how long she held the word “wide.” She made him try that exchange once. Then she took one drink, set the cup down, and turned her half of the music so they could both see it.', '红灯亮起前一分钟，梅姨问建舅想把“还”拖多久。建舅说，得看她把“开”拖多久。她叫他把那两句连起来试一回。随后她喝了一口，把杯子放下，又把自己那半张谱转了转，让两个人都看得见。'],
          ['On the air she left him a little longer than she had that afternoon. The note he found had a rough beginning, then grew steadier while he held it. They came down together at the end. At the bakery the late crew missed setting a timer because somebody had turned the radio up. For the rest of the evening they sold the darkest rolls at half price.', '直播里，她比下午多给他留了一小会儿。他找着的音开头有点粗，拖住之后渐渐稳了下来。尾声，两个人一块儿落下去。面包房的晚班有人把收音机开大了，大家忘了定计时器。那晚剩下的时间里，烤得最深的那批面包只收半价。'],
          ['Two weeks later the bakery set out chairs for the first half hour on Saturday. A guitar might turn up if the early driver got away on time. When it did, Mei took the seat next to Jian. She had brought a spare sheet. While the morning crew pulled the first bread from the oven, they began writing a fresh answer.', '两周后，面包房周六开头半小时摆起了椅子。开早班车的人要是能准时走，也许就会带来一把吉他。琴一到，梅姨坐到建舅旁边。她多带了一页空谱。早班的人把头炉面包往外端时，姐弟俩开始写一句新的接唱。'],
        ],
      },
      {
        title: ['A Song with the Radio Off', '关了收音机唱的歌'],
        text: [
          ['During the final six minutes a boy called to thank the bakery for letting him do homework at a corner table. Mrs. Ma had come to collect her bag and heard him through the glass. She wanted to tell him she had moved the table away from the draught. Ben waved her into the spare seat. He held up three fingers for the seconds left and her last words to the boy were, “Bring your brother too.”', '最后六分钟里，有个男孩打电话来谢谢面包房，肯让他在角落的桌上做功课。马婶来拿落下的袋子，隔着玻璃听见了。她想告诉他，桌子已经挪到吹不着风的地方。小本招手让她去坐空位，举着三根手指提醒她还剩三秒。她最后对男孩说：“把你弟也带来。”'],
          ['Ben turned the radio off. Behind the studio glass you could still see the two chairs. Mei sang the first line and waited. Jian sang a word the bakery had remembered and hesitated over the next one. Mei said, “Take it again from halfway.” By the third time you found you knew their answer, though you had never heard them sing it straight through before.', '小本关了收音机。隔着直播间的玻璃，你还看得见那两把椅子。梅姨唱完第一句，等着。建舅唱出面包房帮他记住的一个字，到下一个字就犹豫起来。梅姨说：“从半条街那儿再来。”到第三遍，你发现自己已经会唱接的那句了，从前却一次也没完整听他们合过。'],
          ['On your next visit to the bakery a few people were eating near the door. At the corner table the boy was showing his brother how to divide one roll fairly. From the back came two voices, stopping and starting in the gaps between the trays. Mrs. Ma took the boys a second plate and left the radio switched off.', '你下次去面包房时，有几个人坐在门边吃东西。角落那桌，男孩正教弟弟怎么公平地分一个面包。里间传出两个人的声音，趁着烤盘进出的空儿唱上几句，又停下来。马婶给两个孩子送去第二只盘子，收音机依旧关着。'],
        ],
      },
    ],
  ],
} satisfies BookStory;

import type { BookStory } from '../book-story-types';
import openingExpansion from "./expansions/ielts/1";
import crossingExpansion from "./expansions/ielts/2";
import missionExpansion from "./expansions/ielts/3";
import hearingExpansion from "./expansions/ielts/4";
import plansExpansion from "./expansions/ielts/5";
import endingExpansion from "./expansions/ielts/6";

export default {
  title: ["The 6:20 from Bell Quay", "贝尔码头六点二十的渡轮"],
  expansion: [openingExpansion, crossingExpansion, missionExpansion, hearingExpansion, plansExpansion, endingExpansion],
  aftermathPosition: "after",
  opening: {
    title: ["Two strips of white tape", "两条白胶带"],
    text: [
      [
        "At six in the morning, the smell of bread drifts down to Bell Quay before the passengers do. You're there to replace a timetable. The notice from the district office fits over the old one, except for a white strip a finger wide at the bottom. That's where someone has written in the last crossing by hand.",
        "早上六点，乘客还没到，面包香已经飘到了贝尔码头。你来换时刻表。区政府的新告示刚好盖住旧表，只剩最下面露出一指宽的白边。有人把末班船的时间手写在了那里。",
      ],
      [
        "A woman in green work trousers reads the new heading while you hold the tape between your teeth. ‘Temporary suspension,’ she says. ‘How temporary?’ You tell her the ferry stops on Monday unless the district can agree on a plan. She takes a warm paper bag out of her coat. ‘My shift starts at seven. Which part of that does the district want me to move?’",
        "你用牙咬着胶带，一位穿绿工装裤的女人读出了新告示的标题。‘暂停运营。暂停到什么时候？’你告诉她，除非区里能拿出方案，否则周一就停航。她从外套里掏出一个还热着的纸袋。‘我七点上班。区里是想让我改哪一点？’",
      ],
      [
        "A rope slaps the side of the boat. Ruth, the skipper, has already made the first crossing empty. She sees the notice and keeps one hand on the bollard. You started this job three weeks ago. Until today the ferry was a line in a transport budget, the only one short enough to read on your phone without scrolling.",
        "缆绳啪地打在船舷上。船长露丝已经开着空船完成了今天的第一趟过河。她看见告示，一只手还搭在系缆桩上。你上任刚三周。直到今天，渡轮在你眼里都只是交通预算中的一行，也是唯一一行能在手机上直接看完的条目。",
      ],
    ],
  },
  openingChoice: {
    label: ["Go aboard with Ruth", "跟露丝上船"],
    consequence: ["You take the first passenger crossing with the people who use it every day.", "你和每天乘船过河的人一起坐上了第一趟载客渡轮。"],
  },
  briefing: {
    title: ["A morning to spend", "只剩一个上午"],
    text: [
      [
        "The passenger cabin has two melamine tables. Councillor Bell has spread her papers over both. On the far bank stands the district hospital. With the ferry, the commute from the quay takes nine minutes. By road, on a good morning, it takes forty-three. ‘The vote is at noon,’ she says, tucking an envelope under a mug before the boat can slide it off the table. ‘The finance officer can release money for any of these three plans. The same money, once.’",
        "客舱里有两张三聚氰胺贴面的桌子，贝尔议员把两张都摊满了文件。区医院就在对岸。从码头坐渡轮去上班只要九分钟，走公路，早上路况好的时候也要四十三分钟。‘中午表决。’她把一个信封压在杯子底下，免得船一晃就滑下桌。‘三套方案，财务主管可以为任意一套拨款。这笔钱只能花一次。’",
      ],
      [
        "Ruth pulls out a chair with her foot. ‘You could have told me at six. I'd have put the kettle on.’ Bell starts to reply, then sets down a draft contract for a six-week service, a proposed lease to a local trust, and a tender for a replacement bus. A fresh boat inspection is already scheduled. What she wants from you is evidence about one part of the plan that nobody in her office has seen at close range.",
        "露丝用脚勾出椅子。‘你们六点就可以告诉我，我还能先烧壶水。’贝尔张了张嘴，放下三份文件：维持六周航线的合同草案、把渡轮租给本地公益信托的方案，以及替代公交的招标书。渡轮的新一轮检验已经排好时间。她找你，是因为方案里有些事，办公室从来没人到现场看过，而你来得及查清其中一件。",
      ],
      [
        "The woman in green sits down and opens her bag. Her name is Mina. She breaks the roll in two and passes you the larger half. ‘If you need to find me again,’ she says, ‘ask for the laundry. People always assume I work on a ward.’",
        "穿绿工装裤的女人坐下来，打开纸袋。她叫米娜。她把面包掰成两半，将较大的那半递给你。‘要是还想找我，’她说，‘就去洗衣房问。大家总以为我在病房上班。’",
      ],
    ],
  },
  missions: [
    {
      choice: {
        label: ["Check the landing at low tide", "去看低潮时的登船坡道"],
        consequence: ["You'll see what the word ‘accessible’ means at the bottom of the ramp.", "你将从坡道底端看看‘无障碍’到底意味着什么。"],
      },
      chapter: {
        title: ["The missing inches", "差的那几寸"],
        text: [
          [
            "Pavel has brought a shopping bag strapped to the back of his wheelchair. Out of it comes a tape measure, a thermos and a photograph of a hospital porter easing him backwards down the landing ramp. The photograph is from three weeks ago. ‘He was kind,’ Pavel says, removing a grain of sand from the corner of the print. ‘He also had his hand on the wheels before he asked.’",
            "帕维尔把购物袋绑在轮椅靠背上。他从袋里掏出卷尺、保温瓶，又拿出一张照片。照片是三周前拍的，医院的运送员把他掉过头，小心地沿登船坡道往下推。‘他是好心。’帕维尔拂掉照片一角的沙粒。‘就是还没开口问，就已经抓住轮子了。’",
          ],
          [
            "At low tide the landing is so far below the quay that the ramp gets steep. You've seen a brochure calling the ferry accessible. Now you watch Pavel put both hands on his brakes as soon as the ramp starts to drop. He can time his crossing to the tide, provided the clinic agrees to time his appointment the same way. The road alternative adds more than half an hour, even with a ride waiting.",
            "低潮时，浮台比码头低了一大截，坡道陡了起来。你见过宣传册，说这班渡轮可无障碍乘坐。此刻，坡道刚开始往下，帕维尔就双手扶住刹车。他可以算着潮水过河，只要诊所肯跟着潮水排他的预约。改走公路的话，就算有车等着，也要多花半个多小时。",
          ],
          [
            "He has logged the crossings he could make alone and the ones he couldn't. ‘Your forms always ask whether I got there,’ he says. On the back of today's page, two other passengers have left their phone numbers. You have time to put his experience on the record, or to get the port engineer down here before the tide rises.",
            "他记下了哪些航次能独自乘坐、哪些不能。‘你们的表格永远只问我最后到没到。’今天这一页的背面，另有两位乘客留了电话号码。你可以把他的经历载入会议记录，也来得及趁潮水上涨前请港务工程师到现场走一趟。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Invite Pavel to speak for himself", "请帕维尔亲自在会上发言"],
            consequence: ["The committee will hear how the ramp affects a real appointment.", "委员会将听到这段坡道怎样影响一次真实的就诊。"],
          },
          hearing: [
            [
              "Pavel puts his tide diary on the low table beside the public seats. Bell offers to have you read it aloud. ‘Page two, please,’ he tells you, and when you turn to it he reads it himself. The missed appointment had a charge attached. He paid it yesterday after a letter arrived with the word ‘failure’ in bold.",
              "帕维尔把潮汐日记放在旁听席边的矮桌上。贝尔提出由你代读。‘麻烦翻到第二页。’帕维尔对你说。等你翻到那里，他自己读了起来。错过那次预约要收费。昨天，他收到一封用粗体写着‘失约’的信，便把钱交了。",
            ],
            [
              "‘Could the next operator publish the low-tide hours?’ Ruth asks. Pavel thinks that would help. He asks who will answer the phone when a passenger's appointment falls inside those hours. The finance officer puts her pencil down long enough to let him finish.",
              "‘下一个运营方能把低潮时段公布出来吗？’露丝问。帕维尔觉得有用。他接着问，乘客的预约恰好落在那些时段，会由谁接电话。财务主管放下了铅笔，等他把话说完。",
            ],
          ],
          proceed: {
            label: ["Record the cost of a missed journey", "记下未能成行的代价"],
            consequence: ["The minutes include the appointment charge and Pavel's question about assistance.", "会议纪要写下了失约费用，以及帕维尔对乘客协助提出的问题。"],
          },
          decisionLead: [
            "Before Bell can pass the diary down the table, Pavel slides his appointment letter out from under it. ‘You can put my name and the charge in the minutes. I’ll take the letter back.’ He folds it into his pocket, then asks whether the number for a replacement ride will be on the quay before the first low tide. Bell writes ‘before the first missed crossing’ on the cover of the trial plan.",
            "贝尔正要把日记往桌子另一头传，帕维尔从下面抽出了预约信。‘纪要里可以写我的名字和那笔费用。信我带回去。’他把信折好放进口袋，又问第一次低潮前，码头上能不能贴出预约接送的电话。贝尔在试行方案的封面上写下：‘赶在第一次停航前。’",
          ],
          resolution: {
            index: 0,
            choice: {
              label: ["Fund the trial with an accessible minibus", "拨款试行渡轮，并安排无障碍小巴"],
              consequence: ["When low tide stops a crossing, passengers will have a ride and a number to call.", "低潮停航时，乘客有车可坐，也有电话可打。"],
            },
          },
          aftermath: [
            "Pavel gets a copy of the minutes. Someone has put his name beside the word ‘passenger’. He rings you to ask for a second copy. He wants to take one to the clinic when he asks them to review the charge.",
            "帕维尔收到一份会议纪要。有人把他的名字写在了‘乘客’一词旁边。他打电话来问能不能再给一份。他想拿给诊所，请他们重新审核那笔收费。",
          ],
          outcomes: [
            [
              ["The clinic waives Pavel's missed appointment charge after reading the account he gave the committee. For the rest of the six weeks its receptionist puts a note beside his booking when the appointment coincides with a low tide.", "诊所看了帕维尔在会上讲的经过，免收了他那次失约的费用。六周试行余下的日子，只要他的预约碰上低潮，前台就在预约旁做个标记。"],
              ["Pavel brings her the printed tide table. They spend ten minutes finding a time the following month she could hold for him, subject to whatever the district decides about the service.", "帕维尔把印好的潮汐表拿给她。两人花了十分钟，在下个月找出一个能为他预留的时段，到时还得看区里怎么决定。"],
            ],
            [
              ["The trust uses Pavel's evidence about the missed appointment to set the cancellation rule for its door-to-door bookings. If the driver fails to arrive, the dispatcher has to call the passenger and give a new time.", "信托根据帕维尔讲的那次失约经历，为门到门接送订了取消规则。司机没到，调度员就得给乘客打电话，报一个新的接人时间。"],
              ["Pavel tries the number one Sunday. When a dispatcher gives him a new time, he has enough notice to ask his neighbour to put the dinner they share back in the oven.", "一个周日，帕维尔拨了一回这个号码。调度员报了新的接人时间，他还有工夫请邻居把两人要一起吃的晚饭放回烤箱。"],
            ],
            [
              ["At the first review of the bus contract, Pavel brings his account of the missed crossing. The operator agrees to include people left at a stop in its monthly complaints figures even when they have never reached the ticket reader.", "第一次审查公交合同时，帕维尔带来了自己没坐上渡轮的那份经过。公交公司答应，今后每月汇总投诉时，会把被留在站上的乘客也算进去，即使他们根本没上车刷卡。"],
              ["He asks the hospital porter to keep a plain sheet at the desk for anyone who needs to record a missed pickup. The following week the porter hands it back with the first entry in his own handwriting.", "他请医院的运送员在柜台备一张白纸，谁没等到车都可以记下来。下个星期，运送员把纸还给他，上面第一条是自己写的。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Measure the ramp with the engineer", "和工程师一起测量坡道"],
            consequence: ["The committee will get a measurement it can include in a contract.", "委员会会拿到一项可以写进合同的实测数据。"],
          },
          hearing: [
            [
              "The engineer sets a photograph beside the tide table and presses it flat with her glasses case. The steepest reading came nine minutes before low tide. She runs her nail under the figures. The ramp could be made longer, but its foot would reach beyond the present landing.",
              "工程师把照片摆在潮汐表旁，用眼镜盒压平。最陡的那次读数出现在低潮前九分钟。她用指甲沿着那排数字划过去。坡道可以加长，可末端就会伸出现有浮台。",
            ],
            [
              "Bell asks for a date. The engineer turns over the photograph and sketches a rectangle where the extension would have to go. ‘I can give you a limit today,’ she says. ‘When the ramp exceeds it, passengers need another way across.’ You write that sentence down before the discussion moves on to what another way across costs.",
              "贝尔追问工期。工程师翻过照片，在需要扩建的地方画了个方框。‘今天能给的是一个限值。’她说，‘坡道超过限值，乘客就得有别的过河方式。’你先记下这句话，随后桌边的人开始讨论，换一种过河方式要花多少钱。",
            ],
          ],
          proceed: {
            label: ["Put the access limit on the record", "把通行坡度限值记入档案"],
            consequence: ["The figures will go into the district's next transport specification.", "这组数据将写进本区下一份交通服务技术要求。"],
          },
          decisionLead: [
            "The engineer traces the hinge on the back of her photograph. One end of the arrangement is bolted to the district's quay, the other floats. Bell reaches for the lease plan and asks you to clip the measurement to it. Whoever runs the boat, someone will have to read the slope before opening the gate.",
            "工程师在照片背面沿着铰链的位置划了一道。坡道一端固定在区里的码头上，另一端随水升降。贝尔伸手去拿租赁附图，请你把测量记录夹在上面。往后无论谁开船，都得有人先看坡度，再开登船口的门。",
          ],
          resolution: {
            index: 1,
            choice: {
              label: ["Lease the ferry with a low-tide ride written in", "出租渡轮，把低潮接送写进租约"],
              consequence: ["The district keeps the fixed ramp and the trust arranges rides when the slope exceeds the safe limit.", "固定坡道仍由区里维护，坡度超出安全限值时由信托安排接送。"],
            },
          },
          aftermath: [
            "The engineer sends Pavel the drawing with the water levels marked in blue. He circles the place where the new landing would meet the pavement. The drawing comes back with one question in the margin. Where is the dropped kerb?",
            "工程师把图纸寄给帕维尔，水位用蓝色标了出来。他在新浮台接上人行道的位置画了个圈。图纸送回来时，页边多了一个问题：路缘的斜坡在哪儿？",
          ],
          outcomes: [
            [
              ["The inspector uses the engineer's measured limit to set the trigger for the trial minibus. Pavel comes down on a day near the cutoff and watches Ruth clip the current reading to the inside of the gate.", "检验员根据工程师实测的限值，定下试行小巴何时接替渡轮。有一天潮位接近临界点，帕维尔来到码头，看露丝把当时的读数夹在栅门内侧。"],
              ["From the pavement he can only read it when the gate swings back. He lends her a clothes peg and they try the other side. He can check that spot from the corner before wheeling all the way down.", "他在人行道上得等门打开才能看清。他借了她一个晾衣夹，两人试着夹到另一面。这样他在路口就能看见，用不着摇着轮椅一直走到坡下。"],
            ],
            [
              ["The district engineer takes Pavel's note about the kerb to the handover visit. She finds enough level ground beside the fixed ramp to move a cycle rack and leave a turning space, using the crew already there to mark the boundary.", "区里的工程师交接时带上了帕维尔问路缘的那条批注。她发现固定坡道旁有块平地，挪开自行车架就能腾出轮椅转向的空间，便请正在现场划界的工人顺手挪了。"],
              ["After the ferry reopens, Pavel tries it with a bag of shopping balanced on his knees. A cyclist asks him where the rack has gone. Pavel gets out a pencil and draws him a route on the back of the receipt.", "渡轮复航后，帕维尔把一袋刚买的东西搁在膝上，试着转了一圈。有人骑车来问车架挪到哪儿了。他掏出铅笔，在购物小票背面给人画了条路。"],
            ],
            [
              ["With the ferry retired, the engineer takes the ramp survey to the bus stop nearest Pavel's home. She measures the slope from the shelter to the boarding point and sees that it is steeper than the short approach from the next street.", "渡轮停开后，工程师带着坡道测量图去了离帕维尔家最近的公交站。她量了候车亭到上车点的坡度，发现比从隔壁街绕过来的那段短路还陡。"],
              ["Pavel tries that street on the way back from town. The grocer agrees to bring her display inside until the morning bus has gone. In return he drops her paper through the letterbox on the way home.", "帕维尔从镇上回来时试走了那条街。杂货店老板答应早班车开过再把展示架搬出来。他每天回家经过，就替她把报纸塞进信箱。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Open the workshop log", "去查修理棚的工单"],
        consequence: ["You'll find out what the inspection budget leaves out.", "你将弄清检验预算漏算了哪些事。"],
      },
      chapter: {
        title: ["Thursday in pencil", "铅笔写的星期四"],
        text: [
          [
            "In the workshop behind the quay, Ruth's apprentice Dev holds a light while you lean over the spare pump. A ring of salt marks the bench where it has been sitting. The pump in the boat still works. This one is meant to be ready if it fails. ‘Try lifting that,’ Dev says, and catches the pump before you scrape your knuckles on the underside of the shelf.",
            "码头后面的修理棚里，露丝的学徒德夫打着灯，你俯身查看备用泵。泵放过的地方留着一圈盐渍。船上的泵还在运转，坏了本该马上换这台。‘搬一下试试。’德夫说着接住泵，免得你的手指擦到架子底下。",
          ],
          [
            "The overhaul was included in last year's maintenance budget. The figure buys the new parts and six hours of labour. The boat needs a lift before anyone can fit them, and the lift belongs to a yard upriver. On the draft schedule, the yard appears on Thursday in pencil. Dev shows you the reply from the yard manager. Thursday is when she'll let them know whether she has a slot.",
            "去年的维修预算里已经列了这次大修。那笔钱能买新零件，付六小时工时。可装零件之前得先把船吊起来，起吊设备在上游的船厂。施工计划草案上用铅笔写着‘周四，船厂’。德夫把船厂经理的回复给你看。她周四才会告诉他们能不能腾出时间。",
          ],
          [
            "‘I can do it if they'll let me,’ he says. ‘Ruth has to supervise. I'd like that written down somewhere.’ Through the open door you see Ruth on the boat, scraping old tape from a window with the edge of her thumbnail. You can ask the yard for a firm estimate, or ask Dev to put together the service record the next operator will inherit.",
            "‘只要让我上手，我就能做。’他说，‘露丝得在旁边指导。我希望找个地方把这一条写下来。’门开着，你看见露丝正在船上用指甲刮窗户上的旧胶带。你可以请船厂给个正式报价，也可以请德夫整理维修记录，留给接手渡轮的人。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Call the yard for a firm estimate", "请船厂给出正式报价"],
            consequence: ["You'll have a price for the lift and a date for the next available slot.", "你将拿到吊装费用和船厂最早能安排的日期。"],
          },
          hearing: [
            [
              "The estimate arrives while the finance officer is describing the reserve. You reach across the table with your phone. The next slot the yard can offer is in twelve days. The total includes the lift, three hours on the platform and the launch afterwards. It also includes tax, which the handwritten figure in the old budget leaves out.",
              "财务主管正在介绍储备金，报价发到了你手机上。你把手机递过桌面。船厂最快十二天后能安排。总价包含起吊、占用作业台三小时，以及完工后下水。税也算在内，而旧预算上的手写金额漏了税。",
            ],
            [
              "‘Payable if we cancel?’ Bell asks. You scroll down. The yard charges for a cancellation inside forty-eight hours. Ruth takes a slow breath and moves her mug so the finance officer can spread out a fresh sheet of paper.",
              "‘取消也得付钱？’贝尔问。你向下翻。临近开工四十八小时内取消，船厂会收费。露丝缓缓吸了口气，挪开杯子，让财务主管铺开一张新纸。",
            ],
          ],
          proceed: {
            label: ["Attach the full estimate", "附上完整报价"],
            consequence: ["The reserve calculation now uses the yard's written price and terms.", "储备金按船厂书面报价及条款重新测算。"],
          },
          decisionLead: [
            "The finance officer runs her ruler from the end of the temporary shuttle to the yard date. ‘Two days to lift it and get it back?’ she asks. Ruth shakes her head. ‘The lift is only the start.’ You leave the cancellation terms on top of the estimate so the committee can see what it would cost to hold the slot while someone prices the gap in service.",
            "财务主管用尺子比了比临时接驳结束的日子和船厂给的日期。‘两天够把船吊起来再开回来？’她问。露丝摇头。‘起吊才是开头。’你把取消条款放到报价最上面，让委员们在找人估算停运空档的接驳费用时，也能看到留住这个档期要担多大的风险。",
          ],
          aftermath: [
            "Dev brings the yard's estimate to a training session. On the photocopy he circles the amount and the date on which it expires. There's a space for one more figure underneath. ‘If the yard has to quote again,’ he tells the person sharing his bench, ‘that's where I'd put it.’",
            "德夫把船厂的报价带去上培训课，在复印件上圈出金额和失效日期。下面留了个地方，还能填一个数字。‘船厂要是得重新报价，’他对同一张工作台旁的人说，‘我就把新数字写这里。’",
          ],
          outcomes: [
            [
              ["When the inspector clears the pump mounting, Dev checks the trial's spending against the yard estimate he put on file. With the boat still afloat and the repair paid for, he can tell the committee exactly how much a booked lift would add to a longer service.", "检验员确认水泵底座可以放行后，德夫拿归档的船厂报价核对试行支出。底座修好了，船也没吊起来。他现在能给委员会算清，如果继续运营，预订一次起吊要多花多少钱。"],
              ["The yard needs its dates back before the district will vote. Dev gives up the pencilled slot and rings Ruth as soon as the call is over. She takes the date off the workshop calendar herself.", "区里表决前，船厂就得把档期收回去。德夫取消了用铅笔暂记的时段，一挂电话就通知露丝。露丝自己从修理棚的日历上划掉了那个日期。"],
            ],
            [
              ["The treasurer compares the yard invoice with the full estimate Dev submitted. Dev catches a charge for a disposal job the yard never had to do. The yard issues a credit, which the treasurer puts back into the trust's maintenance reserve.", "财务负责人拿德夫提交的完整报价核对船厂账单。德夫发现其中收了一笔实际没做的清运费。船厂冲减了费用，财务负责人把这笔钱拨回信托的维修储备金。"],
              ["At the end of his shift, Dev calls the yard supervisor to explain how he spotted it. The next invoice arrives with each job on its own line, and his name appears alongside Ruth's on the copy for the boat.", "下班时，德夫给船厂主管打电话，讲自己是怎么看出来的。下一张账单把工序逐项列开，留给渡轮的一份上，他的名字和露丝的并排写着。"],
            ],
            [
              ["Dev rings the yard to cancel the proposed repair after the district signs for the buses. The supervisor asks him to go through the estimate for the dry work with her. She has a smaller boat coming in and wants to know which part he measured himself.", "区里签了公交合同，德夫打电话给船厂，取消原先拟议的维修。主管请他一起过一遍船离水后的工序报价。有条小船快送来了，她想知道哪个部件是他亲手量的。"],
              ["She offers him an interview for the apprenticeship. The time means taking the replacement bus in the other direction from the hospital. He writes the number of that bus on the envelope with his letter inside.", "她给了他一个学徒面试的机会。那个时间，他得坐替代公交往医院的反方向去。他把车号写在装着申请信的信封上。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Put Dev's maintenance record in order", "和德夫整理维修记录"],
            consequence: ["The next person responsible for the boat will know who did the work and who checked it.", "下一个负责这条船的人将知道经手和复核的是谁。"],
          },
          hearing: [
            [
              "You lay the old budget beside Dev's log. One says ‘overhaul’, the other gives the date of each inspection and the name of the person who checked the work. A row about the spare pump is unfinished. Dev has left the signature box blank because he is still waiting for Ruth's sign-off.",
              "你把旧预算和德夫的记录并排摊开。一份只写了‘大修’，另一份列着每次检查的日期和复核人。关于备用泵的一栏还没填完。德夫把签名栏空着，因为还在等露丝签字确认。",
            ],
            [
              "‘The list will go with the boat, then?’ he asks. Bell glances at the lease papers. Ruth puts her own copy on the table between them. ‘And wherever you send me, he gets a copy for his training file,’ she says. Dev looks up at the ceiling until she has finished.",
              "‘这份清单以后跟船一起交接，对吗？’他问。贝尔瞥了一眼租赁文件。露丝把自己那份摆在两人之间。‘还有，不管你们把我安排到哪儿，他得拿一份放进自己的培训档案。’德夫仰头望着天花板，等她说完。",
            ],
          ],
          proceed: {
            label: ["Accept the signed work and the empty box", "一并保留签过字和留空的记录"],
            consequence: ["The service file records both completed inspections and work awaiting sign-off.", "维修档案同时列明了已完成的检验和仍待签字确认的工序。"],
          },
          decisionLead: [
            "The clerk reaches for the log to make a handover copy. Ruth holds it open at the unsigned row and asks her to copy that page as it stands. Then she turns to you. If the ferry stays, she wants inspection time marked on the crew rota. If it goes, Dev needs a copy he can show the yard himself.",
            "办事员伸手拿维修记录，准备复印一份留作交接。露丝把本子摊在没签名的那一栏，请她照原样印这一页。然后她转向你。渡轮要是继续开，她希望在船员排班表上留出检验时间。要是停航，德夫得有一份能自己拿给船厂看的副本。",
          ],
          aftermath: [
            "Dev keeps his copy in a plastic sleeve. At his next training review, he takes it out and runs his finger down the dates. When he reaches the empty box he stops and tells the assessor how close he came to filling it in for the sake of a tidy page.",
            "德夫把副本收在塑料文件套里。下次培训考核，他把它拿出来，指着日期一项项往下讲。讲到空栏时，他停了一下，告诉考核员自己当时差点为了让表格整齐就把它填上。",
          ],
          outcomes: [
            [
              ["Before the trial ends, the inspector asks Dev to show her how he distinguishes a signed check from an empty box. They agree to date the next due check on a separate line, so the relief crew can tell which part still needs looking at.", "试行结束前，检验员请德夫演示怎么分辨签过字的检查项和空栏。两人商定另起一行写下次该查的日期，替班船员一眼就能看出哪个部件还得看。"],
              ["Ruth uses the revised job sheet on her next shift and finds that one date falls beyond week six. Dev tears off a copy for the district. The only work he puts his name to is the work already done.", "露丝下一班用上新工单，发现有个日期已经过了第六周。德夫撕下一份交给区里，只在已经做完的活旁签了自己的名字。"],
            ],
            [
              ["The trust's insurer asks who signed for checks on days when Ruth was away. Dev lays out his signed records and points to the gap he had kept in the log. The insurer uses those pages to draw up a list of tasks the incoming crew must sign for individually.", "信托的保险方问，露丝不在的日子，检查是由谁签的。德夫摊开签过的记录，指出当初留在日志上的空栏。保险方照这几页列了张清单，新船员做完一项就得单独签一项。"],
              ["Dev takes the list round to the relief skipper before her first shift. She asks which tasks he can show her in daylight. He moves his own bench work to the afternoon and meets her at the early bus.", "替班船长第一次上班前，德夫带着清单去找她。她问哪些活能趁天亮时带她做一遍。他把自己的台上活挪到下午，早班公交一到就去接她。"],
            ],
            [
              ["The district uses Dev's record to write the inventory for the idle boat. Where a check is missing, Dev attaches a card to the cabinet with the date it was due, so a caretaker knows which entries to look up before touching anything.", "区里用德夫的维修记录给停用的船编清册。哪项检查没做，他就往柜上挂张卡，写清原定日期，好让看管的人动手前知道该查哪条记录。"],
              ["His training assessor asks him to bring one signed job sheet and one of those cards to his next review. Dev takes them on the Monday bus in the same plastic sleeve. At the yard he asks for a workbench where he can start learning the checks he has yet to sign off.", "培训考核员请他下次带一张签过字的工单，再带一张那样的卡。周一，德夫把两样东西装进同一个塑料文件套，坐公交去了。到了船厂，他问能不能给他找张工作台，好开始学那些自己还没签过字的检查。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Walk the marsh beside the channel", "沿航道边的盐沼走一趟"],
        consequence: ["You'll see how the ferry's route and speed affect the bank.", "你将亲眼看看渡轮的航线和航速怎样影响河岸。"],
      },
      chapter: {
        title: ["The ditch behind the reeds", "芦苇后面的排水沟"],
        text: [
          [
            "You follow Inez, the district's drainage officer, through a gap in the fence. Her boots are too tall for the ditch and too short for the marsh. She tests each step with a stick anyway. At the edge of the ferry channel she parts the reeds to show you a strip of bare earth. ‘This was level with the roots when I came in April.’",
            "你跟着区排水事务主管伊内丝，从栅栏缺口钻进去。她的靴子应付排水沟绰绰有余，进了盐沼却又嫌矮。她还是每一步都先拿棍子探一探。到了渡轮航道边，她拨开芦苇，露出一条光秃秃的泥地。‘四月我来的时候，这儿还跟根须齐平。’",
          ],
          [
            "A small wave from an empty workboat reaches the bank. A piece of earth about the size of a biscuit slides off into the water. Inez waits for the next wave. The erosion has already exposed the end of a drainage pipe. When the pipe blocks, water stays in the ditch behind the allotments for days. ‘Everyone looks across the river,’ she says. ‘I walk along it.’",
            "一艘空作业船掀起小浪，浪头打上河岸，一块饼干大小的泥滑进了水里。伊内丝等着下一道浪。冲刷已经让排水管的一头露了出来。水管一堵，菜地后头的沟能积上好几天水。‘大家都往河对岸看，’她说，‘我是贴着河边走。’",
          ],
          [
            "Ruth is coming back into view. She can run past the reeds at a lower speed, though it will add minutes to the crossing. Inez has pictures from before last winter's storm and four photographs taken since it. They tell you where the bank is going. The two of you still have to work out what you can honestly say about how it got that way.",
            "露丝的船重新出现在视野里。她可以放慢速度驶过芦苇丛，只是过河得多花几分钟。伊内丝带着去年冬天暴风雨前拍的照片，还有风暴后拍下的四张。照片看得出河岸退到了哪里。至于为什么会退到这里，你们还得想好，有哪些话确实有依据。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Watch a slower crossing with Inez", "和伊内丝一起观察低速航次"],
            consequence: ["A short trial will show the immediate effect of reducing speed.", "一次简短的试航将显示降速的即时效果。"],
          },
          hearing: [
            [
              "Ruth starts to tell the committee about the extra four minutes. Inez lets her finish before laying down two photographs. At the lower speed, the wave broke short of the exposed reed roots on that morning's tide. ‘Different water level tomorrow,’ Inez says, tapping the edge of the picture. ‘We'd need to watch it again.’",
              "露丝先告诉委员会，减速会多花四分钟。伊内丝等她讲完，才放下两张照片。用低速行驶，在今早的潮位下，浪还没打到裸露的芦苇根就散了。‘明天水位不一样。’伊内丝敲了敲照片边缘，‘还得再看一次。’",
            ],
            [
              "Behind you, Mina counts four minutes aloud against the time she has to change into uniform. Bell pulls the draft timetable towards her. You put your hand on its top corner so she has to look up before she moves the first sailing.",
              "你身后，米娜小声算着加上四分钟以后，自己还剩多久换工装。贝尔把时刻表草稿往面前拉。你按住纸的上角，让她在改第一班发船时间之前先抬头看看你。",
            ],
          ],
          proceed: {
            label: ["Record the trial and its limits", "记下试航结果及适用条件"],
            consequence: ["The draft route guidance records the observed effect and the tide at which it was seen.", "航线指引草稿记下了观察到的效果以及当时的潮位。"],
          },
          decisionLead: [
            "Mina borrows your pen and writes seven o'clock beside the proposed departure time. That's when she has to turn the laundry key, she says, and the gate takes a minute longer when she has her work bag. Ruth asks for the hospital shuttle's duty number. Bell leaves both times where Mina has put them.",
            "米娜借了你的笔，在拟定的发船时间旁写下七点。她说，那是她必须打开洗衣房的时间，带着上班的包过闸口还要多花一分钟。露丝问医院接驳车的值班电话是多少。贝尔没有动米娜写下的两个时间。",
          ],
          aftermath: [
            "Inez keeps a print of the small wave beside her desk. When somebody from the port borrows it for a meeting, she hands them the tide reading as well. She has written the time in ink on the back of both sheets.",
            "伊内丝把那张小浪的照片放在办公桌旁。港务部门有人来借照片开会，她也把潮位读数一起递过去。两张纸背面的时间都是她用墨水笔写的。",
          ],
          outcomes: [
            [
              ["In the last week of the trial, Inez goes back to the spot in her photograph at a higher tide. The same slow crossing now sends water up a notch on the stake. She gives the new reading to the committee before it votes on any further service.", "试行最后一周，伊内丝趁潮位更高时回到拍照的地方。同样低速驶过一趟，水却比上次多漫过木桩上一格。委员会要为后续服务表决，她先把新读数交了上去。"],
              ["Mina sees the two readings pinned together. She offers to take Inez's place at the fence for the last crossing, after her shift. As the boat passes, she puts her phone away and uses both hands to hold the sheet level.", "米娜看见两次读数钉在一起，就提出下班后替她到围栏边守最后一班船。船经过时，她收起手机，腾出两只手把记录纸端平。"],
            ],
            [
              ["The trust keeps Inez's photograph and its tide reading together in the wheelhouse. After a spring tide, the relief skipper logs wash beyond the first mark at the stated speed. Inez comes out on the next crossing to see where the wash starts.", "信托把伊内丝的照片和潮位读数一起留在驾驶室。一次大潮过后，替班船长记下，照规定速度开，浪还是越过了第一个标记。下一趟她跟船出来，看浪是从哪里起来的。"],
              ["The two women agree which landmark to use for an earlier slowdown on those tides. The skipper pencils the change on the wheelhouse chart, then takes the slower run herself to see how much time to allow.", "两人商定这种潮位下该看哪个地标提前减速。船长在驾驶室的航道图上用铅笔添了一笔，又亲自照这个速度跑一趟，算算得多留多少时间。"],
            ],
            [
              ["Now that the ferry has gone, Inez returns to the photographed bank on a morning with much the same tide. Water still pushes into the exposed soil when a passing workboat rounds the bend. She asks the port to include those movements in its observations.", "渡轮停开后，伊内丝选了个潮位差不多的早晨，回到拍照的河岸。还有作业船从弯道驶过，水照样涌进裸露的岸土。她请港务部门观察时把这类船也算进去。"],
              ["A port worker takes the first watch by the fence. Inez gives him her usual spot on the dry side of the post and goes down to the bus stop with mud already through one shoe.", "第一班由港务部门的人到围栏边守。她把柱子干燥那侧自己常站的地方让给他，自己下坡去公交站，一只鞋已经透进了泥水。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Trace the drainage pipe", "顺着排水管往上查"],
            consequence: ["The repair request will show what the bank protects.", "维修申请将写清这段河岸保护的是什么。"],
          },
          hearing: [
            [
              "A map of the allotments goes up on the wall. Inez shows the route of the pipe with a blunt pencil. One of the councillors points to a dry patch on the aerial photograph. ‘That's where the old ditch was,’ he says. Inez draws a second line. The allotment holders dug it after the flooding in February.",
              "菜地地图挂在墙上。伊内丝用一支钝铅笔指出管线走向。一名议员指着航拍图上一片干地。‘老排水沟以前在那儿。’他说。伊内丝又画了一条线。二月水淹之后，租菜地的人自己挖了这条新沟。",
            ],
            [
              "The pipe needs work before the next spell of heavy rain. Some of the damage was already present before last winter's ferry timetable began. Bell takes the repair request out of the pile marked ‘Transport’ and asks where it should go. Inez is on her feet before she finishes speaking.",
              "赶在下一场大雨前，排水管得修好。部分损坏在去年冬季渡轮时刻表启用前就有了。贝尔从写着‘交通’的一摞文件里抽出维修申请，问该交给谁。她还没说完，伊内丝已经站了起来。",
            ],
          ],
          proceed: {
            label: ["File the drainage repair request", "正式提交排水维修申请"],
            consequence: ["The damaged pipe gets its own work order with a mapped location.", "受损的排水管列入独立工单，并标出了地图位置。"],
          },
          decisionLead: [
            "The clerk brings back a work order with a blank for a site contact. Inez puts her own number there, then asks you to leave the fence key with her. If the pipe crew has to close the path in front of the allotments, she'll need the transport office to tell her which stop to send people to.",
            "办事员拿回一张工单，现场联系人一栏还空着。伊内丝填上自己的电话号码，又请你把围栏的钥匙留给她。要是维修队得封上菜地前的小路，她得请交通办公室告诉她，该让乘客去哪个站。",
          ],
          aftermath: [
            "Inez keeps a photograph from before the drainage work. In it, a blue stake stands half a metre to one side of a row of beans. A plot holder had phoned to explain that the first stake was right in the middle of the row. Afterwards, Inez had gone round with a flask and a map so they could agree on a way through the fence.",
            "伊内丝留着一张排水施工前的照片。照片里，一根蓝桩立在一排豆苗旁，隔着半米。最早那根桩正插在豆苗中间，一位菜地租户打电话来说了这件事。后来，伊内丝带着保温瓶和地图上门，两人这才商量好从围栏哪里进出。",
          ],
          outcomes: [
            [
              ["During the trial, Inez uses the drawing attached to the drainage request to compare water above and below the pipe. After a still morning with no sailings, one corner of the path is already under water. Her figures give the drainage crew a place to start looking upstream.", "试行期间，伊内丝照维修申请附的图比较管道上下游的水位。有个早晨没有航次，水面也平静，小路的一角却已经淹了。她记下的数字让排水队知道往上游从哪里查起。"],
              ["A plot holder offers to read the upper mark while she watches the lower one. They agree to come back after rain even if the district's six weeks are over by then.", "一位菜地租户提出替她看上头的记号，她守下头。两人约好下雨后再来一次，到时候即使区里的六周试行已经结束，也照来。"],
            ],
            [
              ["After the trust has run its first month of sailings, Inez puts the drainage work order and the trust's log side by side. Silt now gathers on the inside of the culvert even on days with few crossings. The drainage team adds that spot to its own rounds.", "信托开航满一个月后，伊内丝把排水工单和信托的航行日志摆在一起对照。如今即使航次少，涵管内侧也会积泥。排水队把这个位置加进了自己的巡查路线。"],
              ["She walks the new route with the worker who will do the rounds. At the gate of the allotments she introduces him to a plot holder, who shows him how to lift the latch without rattling the whole fence.", "她陪负责巡查的工人走了一遍新路线。到菜地门口，她把他介绍给一位租户。租户教他怎么提起门闩，才不会弄得整段围栏哗啦响。"],
            ],
            [
              ["The drainage team uses Inez's original repair request to locate a second access cap when the bus is already running. It is under the corner of a raised bed. The plot holder agrees to give up that corner until the team has finished tracing the blockage.", "公交已经开起来了，排水队照伊内丝原先的维修申请找到第二个检修盖。盖子在一处高畦的角上。菜地租户同意先腾出那个角，等排水队查完堵塞的地方再种。"],
              ["Inez helps her shift the seedlings into spare pots. After the path opens again, the woman leaves one pot just inside the gate for the driver who had called out the temporary stop each morning.", "她帮租户把菜苗挪进空花盆。小路重新开放后，妇人在门里留了一盆，送给每天早晨替大家报临时站的司机。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Count the unrecorded journeys", "清点没入账的航次客流"],
        consequence: ["You'll find out what the ticket figures can tell the district.", "你将弄清区里能从售票数据中看出什么。"],
      },
      chapter: {
        title: ["A roll of blank tickets", "一卷空白船票"],
        text: [
          [
            "At the kiosk, Oona is rationing the last roll of paper. People with a weekly pass show it through the window and walk straight on. She usually presses a key to count them, but the key has stuck twice this morning. A couple with a buggy go through while she is prising it up with the handle of a spoon.",
            "售票亭里，乌娜正省着用最后一卷票纸。持周票的人隔着窗口亮一下就直接上船。平时她会按键记录，光是今早那个键就卡了两次。她正用勺柄往外撬，一对推婴儿车的人从窗口走了过去。",
          ],
          [
            "The monthly revenue figure is solid because the card payments reconcile. The passenger total relies on the faulty key and on a notebook kept beside the gangway. The forecast for winter uses that total. Oona shows you an empty column headed ‘concession’. It covers free journeys for eligible passengers. One of her Sunday shifts has five names in the margin and no figures at all in the column.",
            "每月收入数字是可靠的，因为刷卡款都能对上账。客流总数则靠那个卡住的键和舷梯边一本笔记本来统计。冬季客流预测就用的这个总数。乌娜指给你看空着的‘优待’栏，符合条件的乘客免费过河，都应填在这里。她一个周日班次的记录里，页边写了五个人名，那一栏却一个数字也没有。",
          ],
          [
            "‘You can take the notebook if you promise to bring it back today,’ she says. On the next boat you could count passengers at the gate, but it would give you one morning. Or you could compare the payment records and identify which categories have no dependable count. Outside, the buggy has caught a wheel against the gate. Oona puts the spoon down and goes to help.",
            "‘你答应今天还，我就把本子借给你。’她说。下一班船你可以到登船口点人数，但那只管得到今天早上。你也可以核对收款记录，指出哪些乘客没有可靠的统计。外面，婴儿车的轮子卡在了门边。乌娜放下勺子出去帮忙。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Count passengers at the gate", "到登船口现场清点"],
            consequence: ["You'll bring a direct count from a morning departure.", "你将带回一个早班航次的实测人数。"],
          },
          hearing: [
            [
              "You counted thirty-one people on the 8:40. The terminal report shows eighteen entries. Oona stands at the door of the meeting room to hear you read out both figures. When someone asks whether she could count on Sunday too, she says, ‘Would that be before or after I sell the tickets?’ A few people laugh and then see that she is waiting for an answer.",
              "八点四十那班你数了三十一人。终端报表只有十八条记录。乌娜站在会议室门口，听你把两个数字都念出来。有人问她周日能不能也点一下人数。‘那是卖票之前，还是卖票之后？’她问。几个人笑了，随后发现她真在等答复。",
            ],
            [
              "The sample gives you one morning sailing. You ask the finance officer to pay for a second pair of hands if the district wants a count across the week. She picks up her pencil. Oona comes in and finds a seat.",
              "这次抽样只覆盖早上一班船。你请财务主管记下，要是区里想统计整周客流，就得出钱再请一个人帮忙。她拿起铅笔。乌娜走进来找了个座位。",
            ],
          ],
          proceed: {
            label: ["Request paid counts at different times", "申请安排付费的分时段客流统计"],
            consequence: ["The first count is filed with its departure time and a request for paid survey hours.", "首次清点记录载明了发船时刻，随附有偿调查工时的申请。"],
          },
          decisionLead: [
            "Oona stops the clerk from stapling the count to the draft budget. She wants a place on the survey sheet for the last boat of the day. ‘Put the time down first,’ she says. ‘If they can only pay for mornings, I want to see which trips we've left out.’ The clerk slips the untacked sheet under the trial timetable.",
            "办事员要把客流记录订到预算草案上，乌娜拦了一下。她想在调查表上给每天的末班船留一栏。‘先把时间写上。’她说，‘要是钱只够数早班，我也得看得出漏了哪些航次。’办事员把没订上的那张纸塞到试行时刻表底下。",
          ],
          resolution: {
            index: 0,
            choice: {
              label: ["Use the trial to count morning and evening riders", "利用试行期清点早晚班客流"],
              consequence: ["Paid counts across the timetable will inform the next budget vote.", "调查员将有偿清点各时段的客流，供下次预算表决参考。"],
            },
          },
          aftermath: [
            "When the district arranges its next passenger count, the observer calls Oona. She asks to see the form before she gives any advice. There's an ordinary little box this time for the people who turn up with a pass. Oona asks if they can add one more, for children too young to need a ticket.",
            "区里安排下一次客流统计时，调查员给乌娜打了电话。乌娜说，先让她看看表格再提建议。这回，拿通票来的人在表上有一个普普通通的小格子。乌娜问，能不能再加一格，记那些年龄太小、还不用买票的孩子。",
          ],
          outcomes: [
            [
              ["On the morning of the vote, Oona brings the observer's gate sheets to the table. Two carers often travel with a child who never appears in the takings. She points out where they sit together and gets the passenger tally in the draft corrected.", "表决当天早上，乌娜把调查员在登船口填的表带到桌上。两位护工常带着一个孩子一起坐船，票款上从没记过那个孩子。她指出三个人平常坐在一起的位置，请人改正草案里统计的乘客人数。"],
              ["One of the carers asks her whether the last crossing will stay. Oona shows him the time of the vote and offers to take a note from him. He writes it on the back of his shift slip while she finds an envelope.", "一位护工问她末班船会不会留下。乌娜指给他看表决时间，说可以替他捎张条子。她找信封时，他就在轮班单背面写了起来。"],
            ],
            [
              ["Once the trust's weekly pass is on sale, Oona uses the gate count to show the treasurer how many schoolchildren travel with adults who buy passes. He adds a head count to the crew's evening routine so the booking sheet captures the seats they will need.", "信托开卖周票后，乌娜用登船口的统计给财务负责人看，有多少学生跟着买周票的大人一起坐船。他请船员晚班照例再点一次人数，好在订位表上留足实际需要的座位。"],
              ["Oona tries the new sheet during the busiest departure in the first fortnight. A child offers to count the people beside him. She asks him to start again at the gate, and he waits there for his father to catch up.", "头两周里，乌娜挑最忙的一班试填新表。一个孩子自告奋勇，要数身边有几个人。她请他从登船口重新数。他站在那里，等父亲赶上来。"],
            ],
            [
              ["Oona compares her old gate counts with the first bus report and finds the crowded departure has shifted half an hour later. The operator checks at the stop and moves a larger bus from a quieter trip within its contracted timetable.", "乌娜拿以前在登船口数的人数对照第一份公交报表，发现最挤的那班晚了半个钟头。公交公司派人到站上核实，随后在合同班次内，把冷清时段的一辆大车调了过来。"],
              ["A father who used to fold his pushchair on the pavement brings his daughter aboard while she is still asleep. Oona sees him from the stop. He makes it as far as the buggy bay and settles her blanket while another family boards.", "有位父亲从前得在人行道上先把童车折起来，这次女儿还睡着，他就连车带孩子一起推上去了。乌娜在站上看见他走到童车停放区，趁另一家人上车，替女儿掖好毯子。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Reconcile the payments with the register", "把收款和登船记录对一遍"],
            consequence: ["The budget will show which figures are reliable and which need replacing.", "预算会标明哪些数字可信、哪些需要重新统计。"],
          },
          hearing: [
            [
              "The finance officer keeps the revenue column. You watch her ruler travel across the page and pause at the passenger total. When she takes it out of the winter forecast, the predicted subsidy per passenger goes blank. Bell leans over to see whether the formula is broken.",
              "财务主管保留了收入一栏。你看着她的尺子横着移过去，停在客流总数上。她把总数从冬季预测表里删掉后，预计人均补贴那一格就空了。贝尔探头去看公式是不是坏了。",
            ],
            [
              "‘There is a formula,’ you say. ‘We need to know how many people travel for that amount of money.’ Oona pulls a second chair over for the councillor behind her. ‘And a few of them travel twice a day,’ she adds.",
              "‘公式有。’你说，‘我们还得知道，这笔钱运了多少人。’乌娜给身后的议员拉来第二把椅子。‘而且有些人一天坐两趟。’她补了一句。",
            ],
          ],
          proceed: {
            label: ["Publish a qualified forecast", "公布注明数据局限的预测"],
            consequence: ["The district keeps the revenue figure and marks the passenger estimate as incomplete.", "区里保留收入数字，并把客流估算注明为数据不全。"],
          },
          decisionLead: [
            "Oona takes the notebook back and checks the pages where passengers' names are written in the margins. She asks the clerk for a fresh sheet for the public figures. As she leaves, she taps the bus tender with one knuckle. ‘Ask them what the reader does when somebody changes buses. That's two taps to get to one place.’",
            "乌娜接回笔记本，检查了那几页在页边记有乘客姓名的记录，请办事员另拿一张纸来写公开数据。临出门时，她用指节敲了敲公交招标书。‘问问他们，乘客换车时读卡器怎么记。去一个地方，可要刷两次。’",
          ],
          resolution: {
            index: 2,
            choice: {
              label: ["Sign the bus contract and track transfers", "签订公交合同，并统计换乘"],
              consequence: ["The replacement runs for a year, with ridership and transfers reported alongside receipts.", "替代公交运营一年，客流和换乘数据将与票款收入一同公布。"],
            },
          },
          aftermath: [
            "The next report arrives with a blank cell and the explanation in the body of the page. Oona reads it at the kiosk, rolls up the paper and lets it unroll again. She asks for a spare copy to leave where the passengers can see it.",
            "下一份报告到了，有个单元格空着，原因就写在正文里。乌娜在售票亭读完，把纸卷起来，又让它自己展开。她多要了一份，准备放到乘客看得见的地方。",
          ],
          outcomes: [
            [
              ["The trial observer brings Oona a column of cash readings that doesn't match his count. She goes through one departure with him at the kiosk and shows how a single payment can cover a whole family. He adds a space for the number of passengers covered by a sale.", "试行调查员拿一列收款数来找乌娜，怎么也和人头数对不上。她在售票亭陪他查了一班，让他看一笔收款怎样就能付全家的船票。他添了一栏，记每笔交易实际有几个人乘船。"],
              ["Oona checks the corrected report before the next vote. She takes the loose original to the district office and asks the clerk to leave it attached, so the committee can see why the second figure changed.", "下次表决前，乌娜核对了改过的报表。她把原来那张散页带去区里，请办事员继续附在后面，好让委员会看明白第二个数为什么变了。"],
            ],
            [
              ["Oona's reconciliation helps the treasurer distinguish advance subscriptions from fares earned on sailings. At the first review of the capped pass, he can show what the trust has taken that week and how much of the wages it still has to meet from subscriptions.", "乌娜核对的账帮财务负责人分清，哪些是预先缴的认缴款，哪些是开船挣来的票款。第一次复核封顶周票时，他能说清信托本周收了多少钱，还有多少工资得从认缴款里出。"],
              ["He asks Oona to show him how to close the till on her day off. She lets him write the last line, then opens the drawer again so he can count the float for whoever comes in tomorrow.", "财务负责人请乌娜教他怎么在她休息时结账。她让他填好最后一行，又把抽屉打开，让他给明天接班的人点齐找零。"],
            ],
            [
              ["After through tickets go on sale, Oona asks the operator to check a day when the fare total falls but the boarding count rises. Its analyst traces the difference to passengers changing buses on a single ticket and includes that distinction in the contract report.", "通票开卖后，乌娜请公交公司查一天的账，那天票款少了，上车人次却多了。分析员查出，差额来自持一张票换车的乘客，便在合同报表里把这部分单列出来。"],
              ["Oona makes a copy for the kiosk window before she hands back her key. When Mina comes by after work, she can check the new figures from the pavement. She taps the glass once where the transfers are printed.", "乌娜交还钥匙前印了一份，贴在售票亭窗上。米娜下班路过，站在人行道上就能看清新数字。她在印着换乘数据的地方轻轻敲了一下玻璃。"],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ["Evidence at the long table", "长桌前的证词"],
  decision: {
    title: ["The money runs once", "这笔钱只能花一次"],
    text: [
      [
        "The fire door has swung shut behind the last witness. Bell puts the same three documents in a row. The six-week trial would retain Ruth and Dev, pay for independent inspection and provide a minibus when a crossing has to be suspended. A longer service would need a fresh vote and a source of revenue the district hasn't found. Ruth takes off her cap and holds it between her hands.",
        "最后一位证人离开，防火门在身后合上。贝尔把那三份文件重新排开。六周试行方案能留下露丝和德夫，支付独立检验费用，并在航次停开时安排小巴。运营要延长，就得重新表决，还得找到区里眼下没有的收入来源。露丝摘下帽子，两手捧着。",
      ],
      [
        "At the empty end of the table, a local trust has left an offer to lease the ferry. It can pay Ruth and Dev from subscriptions while it builds up fare revenue. The district would fund the handover and keep the ferry off the water until the trust has insurance, the boat has passed inspection and the crew is in place. There's a road shuttle to cover the first fortnight. The trust's letter gives no date for the first crossing. Ruth asks to see the wage clause before anyone calls it her plan.",
        "桌子空着的那头，放着本地公益信托提出的渡轮租赁要约。积攒票款收入的这段时间，信托可以用认缴款给露丝和德夫发工资。区里负责交接费用，等信托投了保、船通过检验、船员全部到位，渡轮才重新下水。头两周有公路接驳车。信托的信上没有首航日期。露丝说，谁要说这是她的方案，先给她看看工资条款。",
      ],
      [
        "The bus tender buys one year of scheduled road service and settles the final ferry payroll. The route can start on Monday, but Mina will have to leave home before her daughter wakes. Bell turns the three sheets to face you. There's space on each for a recommendation, then the committee's signatures. Outside, the ferry gives two short blasts of its horn, and a cup rattles against its saucer.",
        "公交招标方案能买下一整年的定班公路服务，也能结清渡轮船员的最后一笔工资。公交周一就能开，可米娜必须在女儿醒来前出门。贝尔把三份纸转向你。每份都留了写建议的位置，再往下是委员会签字栏。外面，渡轮短短地鸣了两声笛，一只杯子碰得杯碟轻响。",
      ],
    ],
  },
  resolutions: [
    {
      label: ["Fund a six-week ferry trial", "拨款试行六周渡轮服务"],
      consequence: ["The district keeps the ferry while it measures the service and seeks a permanent budget.", "区里暂时保留渡轮，评估运营情况，同时寻找长期经费。"],
    },
    {
      label: ["Lease the boat to the local trust", "把渡轮租给本地公益信托"],
      consequence: ["The trust takes on the wages, insurance and maintenance once its lease begins.", "租赁生效后，工资、保险和维修由公益信托承担。"],
    },
    {
      label: ["Retire the ferry and sign the bus contract", "停开渡轮，签订公交合同"],
      consequence: ["The district guarantees a replacement route for a year and closes the ferry service.", "区里停开渡轮，并保证替代公交路线运营一年。"],
    },
  ],
  endings: [
    [
      {
        title: ["Room for one more chair", "再留一把椅子的地方"],
        text: [
          [
            "On the first low-tide Monday of the trial, Pavel comes to check whether the promised minibus is real. It is waiting beside a wheelie bin with its rear doors locked. The driver has stopped for a cup of tea. When you ring him, he comes out in his shirtsleeves, tea in hand. ‘I thought you'd be here at twenty past.’ Pavel lifts an eyebrow. The dashboard clock says twenty-one past.",
            "试行期间第一次低潮赶在了周一，帕维尔来看看承诺的小巴是不是真的有。车停在带轮垃圾桶边，后门锁着。司机去喝茶了。你打了电话，他穿着单衬衫、端着茶出来。‘我以为您二十分到。’帕维尔抬了抬眉毛。仪表盘上的钟显示二十一分。",
          ],
          [
            "The driver opens the doors and asks Pavel how he'd like to board. You move a folding chair with a loose leg to the front so there is room for a second wheelchair at the back. Then you ring the clinic and ask them to move the appointment fifteen minutes. You call while Pavel is there to hear the answer.",
            "司机打开车门，问帕维尔打算怎么上车。你把一把腿松了的折叠椅移到车厢前面，给后面腾出第二辆轮椅的位置。接着你打给诊所，请他们把预约往后挪十五分钟。你当着帕维尔的面打，让他也能听见答复。",
          ],
          [
            "By the sixth week, the board at the quay has room for the minibus times and the driver's number beside the ferry schedule. Pavel comes back with a thick black pen. ‘They'll change again when you vote,’ he says, handing it to you. ‘Keep it.’",
            "到了第六周，码头告示牌已经能在渡轮时刻表旁边列出小巴的发车时间和司机的电话号码。帕维尔拿来一支粗头黑笔。‘等你们再投一轮票，时间还会改。’他把笔递给你，‘留着吧。’",
          ],
        ],
      },
      {
        title: ["On the lease plan", "写进租赁附图"],
        text: [
          [
            "The new trust treasurer arrives at the quay carrying a page covered in pencilled subscriptions. He wants to know how the trust can promise an accessible crossing with a landing it does not own. You go back to the district office for the lease plan. The last red line of the property boundary runs right through the middle of the ramp.",
            "新任信托财务负责人拿着一张用铅笔记满认缴款的纸来到码头。他想知道，浮台又不归信托所有，信托怎么能承诺无障碍过河。你回区政府找出租赁附图。标示产权边界的最后一条红线正好从坡道中间穿过。",
          ],
          [
            "Pavel sets his thermos down on the drawing to keep it open. The district agrees to look after the fixed ramp, and the trust takes responsibility for a door-to-door ride when a sailing falls outside safe limits. The treasurer stops by a window to ring the taxi company and ask what one of those rides actually costs.",
            "帕维尔把保温瓶压在图纸上，免得它卷起来。区里同意负责固定坡道的维护，遇到超出安全限值的航次，信托则负责提供门到门接送。财务负责人走到窗边停下，打电话给出租车公司，问接送一趟实际得花多少钱。",
          ],
          [
            "On the first Sunday back, Pavel reaches the bottom of the ramp and turns his chair to look upriver. From where you stand you can see him lift a hand. He's waving to someone on the boat. Next to your elbow, a small sign carries a booking number in letters large enough to read from his seat.",
            "复航后的第一个周日，帕维尔来到坡道底下，掉转轮椅朝上游望去。你站在那里，正好看见他抬起一只手。他在向船上的人打招呼。你手肘旁边有块小牌子，上面的预约号码字号够大，他坐在轮椅上也能看清。",
          ],
        ],
      },
      {
        title: ["Kerbside", "路缘边"],
        text: [
          [
            "The new bus stops outside the hospital on its first morning. On the diagram the stop is level with the entrance. The entrance on the diagram is the one the vans use. Pavel rings while you're taking your coat off in the office. ‘The driver can get the ramp out,’ he says. ‘Could you come down and see where it goes?’ You put your coat back on.",
            "替代公交第一天开到医院门外。示意图上，站点正对入口。可图上那个入口是货车用的。你在办公室刚脱下外套，帕维尔就来了电话。‘司机能把坡板放下来。’他说，‘你能来看看坡板搭在哪儿吗？’你又把外套穿上。",
          ],
          [
            "The ramp ends on a strip of gravel beside an unloading bay. You walk with the driver to the outpatient entrance and watch two vans take the corner. The driver tries the turn himself after the vans leave. By Friday the operator has permission to stop against the raised kerb there. The change puts another bend in the route and saves Pavel the length of a car park.",
            "坡板的一头落在卸货区边上的碎石地里。你跟司机一同走到门诊入口，看两辆货车转过弯。等货车走后，司机自己也试开了一趟。到周五，公交公司获准在那里的高路缘边停靠。路线多拐了一个弯，帕维尔少走了一整个停车场。",
          ],
          [
            "You bring him the replacement timetable. He counts back from his next clinic slot and puts a ring around a time fifty minutes earlier. Then he puts the leaflet inside his jacket and asks you to show him where the new stop is printed. He wants one he can hand to the porter.",
            "你把新时刻表拿给他。他从下次门诊的预约时间往前推，把早五十分钟的发车时间圈了起来。然后他把传单放进夹克里，又请你指一指新站点印在哪儿。他想再拿一份给医院的运送员。",
          ],
        ],
      },
    ],
    [
      {
        title: ["The first task on the board", "工单板上的第一件事"],
        text: [
          [
            "Three days into the trial, the inspector finds a defect in the pump mounting. She shows it to Dev with the tip of a screwdriver. He sees it as soon as she points. The trial timetable goes up on the workshop wall with three days crossed through, and the minibus starts arriving at the quay instead of the gangway opening.",
            "试行第三天，检验员发现水泵底座有一处缺陷。她用螺丝刀尖指给德夫看，她一指，他就看出来了。试行时刻表贴在修理棚墙上，划掉了三天。码头的舷梯不再打开，接替渡轮的小巴开了过来。",
          ],
          [
            "The mounting can be replaced at the quay without lifting the boat. Ruth works next to Dev while he removes the old part. He tries the wrench twice before it catches. ‘There you go,’ she says quietly. Across the bench sits the repair budget you signed. Until you see him lift the part out and place it on a rag, you had thought of it as the price of a boat being on time.",
            "底座可以在码头换，不必把船吊起来。德夫拆旧零件时，露丝就在他身边。他试了两次才用扳手卡住。‘这就对了。’她轻声说。工作台那头放着你签过的维修预算。直到亲眼看见他把零件取出来放在抹布上，你才发觉自己先前只把这笔钱当成让船准点发出的费用。",
          ],
          [
            "On the boat's first morning back, Dev is still at the quay once it has left. The inspector has signed the release in blue. He adds his name to the job sheet in the same colour and takes both pages to the workshop. At the door he turns and asks when the next inspection is due.",
            "渡轮恢复运营的第一天早上，船开走了，德夫还在码头上。检验员用蓝笔在放行单上签了字。他用同样的颜色在工单上签名，拿着两张纸回修理棚。走到门口，他回身问下次什么时候检验。",
          ],
        ],
      },
      {
        title: ["The lift upriver", "上游的起吊设备"],
        text: [
          [
            "The trust's first maintenance payment buys three hours in the yard upriver. On the morning of the lift, the treasurer comes along carrying a hard hat with the price sticker still on. He watches the hull come out of the water and sees a length of loose rubber trailing below it. For a moment you can hear the drops hit the river one by one.",
            "信托拨出的第一笔维修费，买的是上游船厂三小时的作业时间。起吊那天早上，财务负责人也来了，带的安全帽上还贴着价签。他看着船体离水，看见下面垂着一截松脱的橡胶。有那么一会儿，水珠一滴滴落回河里的声音都听得见。",
          ],
          [
            "‘What's that?’ he asks. Ruth puts down her clipboard and walks him over to the yard supervisor. They agree that approved extra work can be paid from the trust's reserve. You see him look at the figures tucked inside his hard hat before he signs. The subscriptions on that sheet include a pound a week from a boy who uses the ferry to get to college.",
            "‘那是什么？’他问。露丝放下夹板，领他去找船厂主管。三人商定，经批准的追加维修可以动用信托储备金。他签字前，你看见他低头瞧了瞧塞在安全帽里的账目。认缴名单上有一笔每周一镑的钱，来自一个坐渡轮去读书的男孩。",
          ],
          [
            "The boat passes inspection the following week. Ruth hands the treasurer the signed papers and climbs aboard. He waits at the window to pay his fare. When Dev pushes it back across the counter, the treasurer shakes his head and puts another coin beside it.",
            "渡轮在下一周通过了检验。露丝把签字文件交给财务负责人，自己上了船。他在窗口等着买票。德夫把钱推回来，他摇摇头，又在旁边放下一枚硬币。",
          ],
        ],
      },
      {
        title: ["The set of keys", "那串钥匙"],
        text: [
          [
            "On the last afternoon of ferry service, Dev brings a set of keys to the district office. One has a washer threaded through it so you can find it with gloves on. ‘That's for the cabinet with the manuals,’ he says. You look for a box labelled Workshop and end up emptying out a drawer.",
            "渡轮运营的最后一个下午，德夫带着一串钥匙来到区政府。一把钥匙上穿了个垫圈，戴着手套也能摸出来。‘那是放维修手册的柜子钥匙。’他说。你想找个写着‘修理棚’的盒子，最后只好腾空一个抽屉。",
          ],
          [
            "The district pays the crew through the end of their contracts. Ruth is offered cover shifts on a vessel upriver. Dev asks her to read the letter he has drafted to the yard manager about an apprenticeship. She takes out a pen. ‘Tell her which parts you've fitted,’ she says, and waits while he finds the page with the dates.",
            "区里按合同把工资发到期。有人请露丝去上游的一艘船临时顶班。德夫写了封信，想问船厂经理招不招学徒，便请她看一眼。她拿出一支笔。‘告诉她你装过哪些零件。’她说，等着他找出记着日期的那一页。",
          ],
          [
            "On Monday the first bus turns up with its destination spelled wrong. You climb aboard and tell the driver, who reaches up and changes the display one letter at a time. While she works, you hold the keys in your coat pocket. The washer is still warm from your hand when you get off at the hospital.",
            "周一，第一班公交开过来，电子牌上的终点站拼错了。你上车告诉司机。她伸手，一个字母一个字母地改。她忙着的时候，你在外套口袋里攥着那串钥匙。到了医院下车时，垫圈还带着你手心的温度。",
          ],
        ],
      },
    ],
    [
      {
        title: ["Four minutes on the outward leg", "去程多出的四分钟"],
        text: [
          [
            "The crew enter the slower stretch of the channel in the trial timetable. To keep the hospital connection, the 6:20 moves to 6:16. On day two, Mina arrives at the gate while the gangway is coming up. She stands for a minute with her hands in her coat pockets. Then she takes out her phone and starts looking for someone to open the laundry.",
            "船员把航道的减速段计入了试行时刻表。为了赶上去医院的接驳，六点二十那班提前到六点十六。第二天，米娜走到栅门时，舷梯正在收起。她双手插在大衣兜里站了一会儿，掏出手机，开始找人替她开洗衣房的门。",
          ],
          [
            "You walk round with her after work to ask the hospital shuttle driver whether he can wait on the far bank. He consults a folded duty sheet and says he can wait three minutes without falling behind on his school run. Mina pencils 6:19 beside the first departure. ‘Then I'd only have to find one minute this end.’ He says he'll need it in writing. You produce a pen and they work out who has to sign off on each change.",
            "下班后，你和她绕过去问医院接驳车司机，能不能在对岸多等一会儿。他翻出折好的值班表，说可以多等三分钟，接学生也来得及。米娜用铅笔在首班渡轮旁写下六点十九分。‘那我这头就只用早到一分钟。’司机说，得有人写下来才行。你掏出笔，两人开始商量两处改动分别该找谁签字。",
          ],
          [
            "During the last week of the trial, Mina shares her roll with you again. The boat slips past the reeds and the paper hardly stirs in her lap. ‘I can make this one,’ she says. She leaves a thumb on the page in her diary where the next vote is marked.",
            "试行最后一周，米娜又分了半个面包给你。船贴着芦苇驶过去，她膝上的纸袋几乎没动。‘这一班我赶得上。’她说，拇指却仍按在记着下次表决日期的那一页。",
          ],
        ],
      },
      {
        title: ["A line on the water", "水面上的一条线"],
        text: [
          [
            "Before the trust takes over, Inez and Ruth go out with a chart. The drainage crew can clear the pipe, but it can't keep passing boats from washing earth into its mouth. Ruth agrees to slow down along the exposed bank while Inez checks it at different tides. The relief skipper will need two clear marks she can see from the wheelhouse, especially if she is making up time after a late departure.",
            "信托接手前，伊内丝和露丝带着航道图出去。排水队可以疏通管道，可过往船只掀起的浪还是会把泥冲进管口。露丝同意驶过裸露的河岸时减速，伊内丝则趁不同潮位去察看。替班船长需要两个在驾驶室就能看清的标记，尤其是发船晚了、想追回时间的时候。",
          ],
          [
            "The port puts in the marks. You come back for the first monthly inspection with Inez, who has brought a bag from the allotments to collect sediment at the edge of the ditch. A man carrying a rake comes to ask how long she'll need. His beans are taking water from a clean barrel now, and he wants to know when he can move it back.",
            "港务部门立好了标记。第一次月度巡查，你和伊内丝一起回来。她从菜地带来一个袋子，要到沟渠边取泥沙。一位扛着耙子的人过来问还得多久。他种的豆子现在得用干净的水桶浇，想问什么时候可以把桶搬回去。",
          ],
          [
            "A ferry rounds the bend. As it reaches the first mark, the note of the engine drops. Inez puts down her bag and checks the water against a wooden ruler. Ruth is watching the bank from above the wheel, close enough to see Inez bend over, too far away to read the mark she has just made.",
            "渡轮转过河湾，到第一个标记时，引擎声低了下去。伊内丝放下袋子，用木尺比照水位。露丝在舵轮后望着岸上，近得能看见伊内丝弯腰，却还远到看不清她刚刚做下的记号。",
          ],
        ],
      },
      {
        title: ["The quiet bank", "安静下来的河岸"],
        text: [
          [
            "After the ferry closes, the reeds stand still on weekday mornings. The drainage ditch still backs up after heavy rain. At the allotments a woman pulls an armful of sodden cardboard from under the beans. Someone has told her the bank will repair itself now that the ferry is gone. ‘Has anyone informed the bank?’ she asks you.",
            "渡轮停运后，工作日早晨，芦苇静静地立着。一场大雨过后，排水沟还是倒灌了。菜地里，一个女人从豆苗下面抽出一抱浸透的纸板。有人告诉她，渡轮没了，河岸会自己恢复。‘那有人通知河岸了吗？’她问你。",
          ],
          [
            "Inez comes with the drainage team and looks at the sediment washed across the path. She picks up a tomato label and hands it to the woman, who tells her it was planted two plots away. The team arranges to record water levels before and after clearing the pipe. You call the depot to ask the bus driver where riders can get off while the footpath is closed.",
            "伊内丝带着排水队来，看了看被冲到小路上的泥沙。她捡起一块番茄种植牌递给那个女人。对方说，这株番茄原来种在隔了两块的地里。排水队安排在疏通管道前后各记一次水位。你打给公交车场，请他们问问司机，小路封闭时乘客能在哪儿下车。",
          ],
          [
            "By evening the water is moving. You stand beside the gap in the fence and hear someone a long way off call for the bus to wait. The woman with the tomatoes pauses, one muddy hand on the gate. Then she lifts the other and calls out too.",
            "傍晚，水流动起来。你站在围栏缺口边，听见远处有人喊，让公交等一等。种番茄的女人停住脚，一只沾泥的手搭在门上，随后也抬起另一只手，跟着喊了起来。",
          ],
        ],
      },
    ],
    [
      {
        title: ["The morning and the morning after", "今天早上，明天早上"],
        text: [
          [
            "The district pays an observer to count at different departures over the six weeks. The evening sailings turn out to carry more workers than the morning ones. On the last Thursday you ask a carer with a wheeled walking frame how long he's used the late trip. He keeps both hands on the frame as the boat pulls out. ‘Since they started it,’ he says. There were six evening trips on the old timetable. The last one, he tells you, is the one he needs.",
            "六周里，区里雇了调查员在不同时段清点客流。结果晚班船载的工人比早班还多。最后那个周四，你问一位用带轮助行架的护工，他坐末班船多久了。船离岸时，他还双手扶着架子。‘从开这班船就开始了。’他说。旧表上每天傍晚有六趟船，他说自己需要的是最后那一趟。",
          ],
          [
            "The draft budget before the next vote keeps the most popular departure in each direction. In the space between the tables you write down who can reach a different sailing and who finishes work after the boat goes. You ask Oona to read it. She comes back with her coat on and a mark by the row for hospital staff.",
            "下一次表决前的预算草案，为两个方向各保留了客流最高的一班。你在表格之间的空隙里写下谁能改坐其他航次，谁在船开走后才下班。你请乌娜看一眼。她穿着外套回来，在医院员工那一行做了个记号。",
          ],
          [
            "‘The cleaners finish later than that,’ she says. You move the lamp so that the two of you can see the figures. The vote is in the morning. Outside, the lights are on in the laundry and you can pick out the windows one at a time.",
            "‘清洁工下班还要晚。’她说。你把灯挪近一些，两个人都能看清数字。表决就在明早。外面，洗衣房的灯还亮着，你能一扇一扇数清那些窗户。",
          ],
        ],
      },
      {
        title: ["The second price", "第二个票价"],
        text: [
          [
            "The trust's first proposed fare is three pounds. Its treasurer comes to the kiosk, where Oona writes three times ten on the back of a complaint form. That is what five round trips to the hospital would cost Mina in a week. He's about to mention the trust's annual subscription when Oona asks him how often he pays an annual bill all at once.",
            "信托最初拟定的票价是三镑。财务负责人来到售票亭，乌娜就在一张投诉表背面写了三乘十。米娜一周去医院往返五次，得花这么多。他正想提信托的年费，乌娜问他，一年一缴的账单，他自己有几笔是一次付清的。",
          ],
          [
            "The trust checks what passengers can pay and puts a capped weekly pass in the lease's fare schedule. You help Oona rearrange the kiosk window for the new fare notices. She puts the price of a single ticket in the bottom corner and leaves the middle of the glass clear for someone to look through and ask a question.",
            "信托调查了乘客能负担的金额，把封顶的周票价格写进租约的票价表。你帮乌娜重新布置售票窗，好把价目表贴上去。她把单程票价放在玻璃下角，正中间留空，方便乘客隔窗看着她问话。",
          ],
          [
            "At the end of the first week, Mina pauses with her pass in one hand and her shopping in the other. The treasurer is here to see how many weekly passes they've sold. Mina asks for a receipt. He looks around for the machine. Oona hands him an ordinary receipt book and gives him the last pen that works.",
            "第一周结束时，米娜一手拿周票、一手拎着买来的东西，停在窗前。财务负责人也在，来看一周卖了多少张周票。米娜要一张收据。他四下寻找打票机。乌娜递给他一本普通的收据簿，又递过去最后一支还能写的笔。",
          ],
        ],
      },
      {
        title: ["A ticket through to the hospital", "一张到医院的通票"],
        text: [
          [
            "The first week's bus receipts are higher than the last week's ferry receipts. The district issues a short statement. Mina brings it to you folded into a square. She has been paying for her daughter to eat breakfast at school so she can catch the bus. At the stop, passengers with free passes tap them on a reader. Their fares contribute nothing to the receipts. The reader counts them all the same.",
            "公交第一周的票款比渡轮最后一周高。区里发了一份简短通报。米娜把通报折成个方块，带来给你看。为了赶公交，她一直在花钱让女儿在学校吃早饭。站点这边，拿免费乘车证的人把证贴到读卡器上。他们不用付票款，读卡器却一样把他们计入客流。",
          ],
          [
            "You sit down with the operator while Oona is waiting to collect her final pay. The bus contract gives them a price for the route, including enough capacity at the times the district specified. Oona checks the operator's new report. It puts boardings beside receipts and gives transfers a column of their own. She waits while you ask how many of those transfers cost a second fare.",
            "乌娜等着领最后一笔工资时，你约公交公司坐了下来。合同按整条路线付费，要求在区里指定的时段有足够运力。乌娜查看公交公司的新报表。上车人次列在票款旁边，换乘另有一栏。你问这些换乘里有多少得再买一张票，她坐在一旁等着听答复。",
          ],
          [
            "The revised ticket lets Mina change buses without paying a second fare. She buys one on a grey Tuesday and keeps it folded in her palm all the way across town. Outside the hospital, she smooths it against the wall to get a picture of the price for her colleagues. Then she checks the time and goes to work.",
            "票制改过以后，米娜换车不用再买一张票。一个阴沉的周二，她买了一张，把票折在手心里穿过整座镇。到了医院外面，她把票在墙上压平，拍下票价发给同事，然后看了一眼时间，进去上班。",
          ],
        ],
      },
    ],
  ],
} satisfies BookStory;

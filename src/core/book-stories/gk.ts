import type { BookStory } from "../book-story-types";
import openingExpansion from "./expansions/gk/1";
import briefingExpansion from "./expansions/gk/2";
import missionExpansion from "./expansions/gk/3";
import testimonyExpansion from "./expansions/gk/4";
import decisionExpansion from "./expansions/gk/5";
import endingExpansion from "./expansions/gk/6";

export default {
  title: ["After the Last Bell", "下班铃响之后"],
  expansion: [openingExpansion, briefingExpansion, missionExpansion, testimonyExpansion, decisionExpansion, endingExpansion],
  aftermathPosition: "after",
  opening: {
    title: ["A Word in Large Type", "印得很大的一个词"],
    text: [
      ["Yun had set the word ‘freely’ in larger type than anything else on the panel. In the old towel mill, where the town's new exhibition was due to open on Saturday, she could read it from the opposite end of the room. The panel said that on the night of the flood, every worker on the evening shift had freely chosen to stay and carry dry towels upstairs for people from the river road. Until today, it had been Yun's favourite sentence.", "云把‘自愿’两个字排得比展板上其他字都大。镇上的新展览定在星期六开幕，地点就是这座旧毛巾厂。她站在展厅另一头，也能看清那两个字。展板上写着，洪水来临的那一晚，晚班的工人全都自愿留下，把干毛巾搬到楼上，分给从河边公路撤过来的人。直到今天，这仍是云最喜欢的一句话。"],
      ["Fang, who had worked beside Yun's mother for eighteen years, read the panel without taking off her coat. ‘I carried towels,’ she said at last. She turned sideways to let a caretaker pass with a ladder. ‘At the end of my shift I asked your father for a way home. My daughter was seven.’ Yun knew the daughter. She now ran the pharmacy and sent her mother home with medicine in carefully folded paper bags.", "方姨跟云的妈妈做了十八年工友，连外套都没脱，就站在展板前看了起来。‘我是搬了毛巾。’她终于开口，侧身让提梯子的看门人过去。‘下班的时候，我找你爸问怎么回家。我闺女那时才七岁。’云认识她女儿。她现在开药店，给妈妈拿药时，总把纸袋叠得整整齐齐。"],
      ["Yun's father had been the shift supervisor. The letter he wrote after the flood, which Yun had quoted in her application to work on the exhibition, said the crew had volunteered. She could hear him now through an open door, offering the caretaker the old stool he used when his knee hurt. Fang pointed to the word Yun had made so large. ‘Who told you how I felt?’", "云的父亲那时是值班领班。洪水过后，他写信说当班工人是自愿留下的。云申请参加布展时，还引用过那封信。此刻隔着一扇开着的门，她听见父亲问看门人要不要坐那张旧凳子。他膝盖疼时常坐它。方姨指着云排得特别大的两个字。‘谁告诉你，我当时是这么想的？’"],
    ],
  },
  openingChoice: {
    label: ["Ask for time to revise the panel", "请求留出时间修改展板"],
    consequence: ["Yun takes the draft off the wall and brings it to the exhibition director.", "云从墙上取下样稿，拿去找展览负责人。"],
  },
  briefing: {
    title: ["Before Six", "六点前"],
    text: [
      ["Ms. Ren spread the draft across a workbench. The main room told the story of the flood, with this panel as the centre of it. ‘I signed that proof yesterday,’ she said. ‘My name will go on the next one too.’ The print shop would take the final file until six. Past six, the board would miss the Saturday opening. The crew that fitted the boards was booked elsewhere for the rest of the month.", "任老师把样稿摊在工作台上。主展厅讲的是那场洪水，这块展板是全厅的核心。‘昨天的样稿是我签的。’她说，‘下一版也会有我的名字。’印刷店六点前都能收最终文件。过了六点，展板就赶不上星期六的开幕，负责安装的人这个月余下的时间都排满了。"],
      ["They already had two signed interview cards. Sun had chosen to stay when she could have gone home with her brother. She remembered her mother arriving with two cold children and a bag of wet clothes. Fang remembered the footbridge disappearing early and asking Yun's father to help her cross the canal. Before leaving to warm her hands, Fang read her own card again. ‘You can use those words,’ she told Yun. ‘That's what I remember.’", "她们手头已经有两份签过字的采访卡。孙姨本来可以搭弟弟的车回家，却决定留下。她记得母亲领着两个冻坏了的孩子来，手里拎着一袋湿衣服。方姨记得人行桥很早就淹没了，也记得自己找过云的父亲，请他想办法送她过河。方姨要去暖暖手，临走前，把自己的卡片重新读了一遍。‘这上头的话你可以用。’她对云说，‘记得的就是这些。’"],
      ["Ms. Ren set a folder of records from the 1998 flood beside the cards. ‘We can establish what happened to the building and when people were paid. For the rest, try asking a question you would still want answered if your father had worked somewhere else.’ The old clock above them had stopped years ago. Yun checked the time on her phone. She had time to follow one line of inquiry before they had to decide what would go on the wall.", "任老师把一袋一九九八年水灾的档案放在采访卡旁。‘厂里发生过什么，工人什么时候领到工资，这些都有据可查。至于其他的，你想想，假如你父亲在别处上班，有什么问题你还是想弄明白？’头顶的老钟早就停了。云用手机看了眼时间。定稿之前，她还来得及认真追查一条线索。"],
    ],
  },
  missions: [
    {
      choice: {
        label: ["Follow the money in the mill records", "顺着工厂账目查那笔钱"],
        consequence: ["Yun asks the retired payroll clerk to help her read the flood records.", "云请退休的工资会计陪她看水灾那几天的记录。"],
      },
      chapter: {
        title: ["The Second Sheet", "第二张表"],
        text: [
          ["Mr. Du sat at the workbench and lined up the rough edges of the papers. There were no entries after seven on the time sheet. On another page, a payment for extra hours appeared three weeks later. ‘The office had shut for the day when the warning came,’ he said. ‘The crew still had to be paid.’ He ran a finger down the figures with the care of someone who half expected a number to move.", "杜师傅坐在工作台前，把几张毛边的纸理齐。考勤表上没有晚上七点之后的记录。另一张纸上，三周以后才出现一笔加班费。‘洪水预警传来的时候，办公室已经下班了。’他说，‘工人的钱总得发。’他仔仔细细用手指沿着一列数字往下移，仿佛哪个数会自己挪地方。"],
          ["Yun asked what her father's letter had been for. Du tapped a code beside the payment. The mill had been short of money long before the flood. The town had opened a special fund to pay people for flood relief, and her father's letter had helped the crew qualify. ‘Would they have been paid for those hours otherwise?’ she asked. Du left his finger on the code. ‘I used to wonder about that,’ he said. ‘I didn't put it in writing.’", "云问父亲为什么写那封信。杜师傅敲了敲钱款旁的编号。厂里在洪水前很久就缺钱了。镇上设了一笔专项经费，给参加救灾的人发补贴。父亲那封信帮当班的人领到了钱。‘没那封信，那几个小时的工钱还会发吗？’云问。杜师傅的手指留在编号上。‘我以前也想过。’他说，‘没写下来。’"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Trace what the fund actually paid", "查清这笔经费到底付了什么"],
            consequence: ["Yun looks for the connection between the letter and the later payment.", "云查找那封信和后来那笔钱之间的联系。"],
          },
          hearing: [
            ["Du slipped a finger under the payment page. The town's approval was folded behind it. It listed extra hours and tied them to the same code. Yun copied the dates before asking whether the workers had been shown the letter. Du turned over the empty back of the approval. ‘I received this. They received their money. It would have been easy to assume that was enough.’", "杜师傅把一根手指插进付款记录下面。镇上的批复折在后头，批的是额外工时，旁边也是同一个编号。云先抄下日期，再问工人们有没有看过那封信。杜师傅把批复翻过来，背面空空的。‘我收到了批复。他们领到了钱。当时很容易觉得，这就够了。’"],
            ["Yun started to circle the word ‘volunteered’ on her copy. She stopped when she saw Du watching her pen. He shifted his chair closer. ‘You can say what I showed you,’ he said. ‘Tell people where to look if they want to check it.’", "云正要把自己那份材料上的‘自愿’圈起来，一抬眼，看见杜师傅正盯着笔尖。杜师傅把椅子挪近。‘我给你看过什么，你可以说。’他说，‘你也告诉大家，想查的话该去哪里找。’"],
          ],
          proceed: {
            label: ["Take the dated references to Ms. Ren", "把标有日期的出处交给任老师"],
            consequence: ["The dates and the fund's approval can be checked against the originals.", "日期和专项经费的批复都能和原件核对。"],
          },
          decisionLead: ["At the workbench, Du handed Yun copies of the approval and the letter. ‘Put the dates where I can see them both,’ he said. She put the papers side by side and left a space beneath each for its source. Du wrote ‘town relief fund’ under one, then slid the pencil over so she could label the other.", "到了工作台前，杜师傅把批复和那封信的复印件递给云。‘把两个日期都露出来，让我看看。’他说。云把两张纸并排摆好，各自在下方留出了标注出处的位置。杜师傅在一张下面写了‘镇救灾经费’，然后把铅笔推给云，请她给另一张也标上。"],
          aftermath: ["The following week, Du helped the archive put the fund approval and the letter in one folder with a note on where each came from. He wrote his name and telephone number at the bottom. ‘For questions about the accounts,’ he told Yun, before adding a time when he would be home.", "下个星期，杜师傅帮档案室把专项经费的批复和那封信放进同一个文件夹，附上一张纸，标明两份材料各自的来处。他在底下写上自己的名字和电话号码。‘有账上的事，可以问我。’他对云说，又添上自己在家的时间。"],
          outcomes: [
            [
              ["A teacher brought her class back to the panel after Du showed her the approval number. She had planned to ask the children why the workers volunteered. Instead she gave each pair a copy of the approval and asked them to find the part that dealt with hours.", "杜师傅把批复编号指给一位老师看后，她又领着全班回到展板前。她原本想问孩子们工人为什么自愿留下，后来给每两人发了一份批复，请他们找出涉及工时的那一段。"],
              ["Du stayed to collect the copies. One came back with a child's question in the margin about who could apply for the money. He took it home and dug out the town circular he had kept in a biscuit tin.", "杜师傅留下来收复印件。有一份的页边写着孩子的问题，问谁有资格申请这笔钱。他把那张纸带回家，从饼干盒里翻出了自己留着的镇上通告。"],
            ],
            [
              ["A clerk at the town hall saw the date on the Saturday panel and offered Du another copy of the approval. Du checked the number against his notes. It turned out to be the acknowledgement of receipt, filed under the same number a week earlier.", "镇政府一位办事员看到周六展板上的日期，说可以再给杜师傅一份批复。杜师傅拿笔记一核对，发现那是早一周归在同一编号下的收件回执。"],
              ["The clerk had been about to clear the duplicate folder. Du walked back with her after lunch. By the time he left, the acknowledgement and the approval each had its own entry in the index.", "办事员本来正要清理那份副本档案。午饭后杜师傅陪她走了一趟。他离开时，收件回执和批复已经分别列进了目录。"],
            ],
            [
              ["During the delay, Du brought the approval to a review with the former packing crew. One worker recognised the code from a notice by the time clock. She said the notice had gone up after she had already asked twice about her pay.", "延期期间，杜师傅带着批复去和老包装工们核对。一位女工认得那个编号，说打卡钟旁的通知上有。那张通知贴出来之前，她已经问过两回工钱了。"],
              ["At her suggestion Du arranged an evening session for people who still worked shifts. He brought tea in a flask and made enough copies that nobody had to give up a place at the table to read.", "照她的建议，杜师傅为还有班要上的人另约了一场晚上的会。他用暖水瓶带了茶，又多印了几份材料，让大家坐在自己的位置上就能看。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Check where the time sheet ends", "查清考勤表记到了哪里"],
            consequence: ["Yun asks what the blank space after seven can tell a reader.", "云问，七点之后的空白能说明什么。"],
          },
          hearing: [
            ["On a normal day the timekeeper drew a line across the page after the last worker had signed out. Yun and Du looked at two dry pages from the week before. On the flood page there was a line in exactly the same place, but scarcely any signatures. ‘I drew that one at the end of the week,’ Du said. The timekeeper had been absent, and Du remembered wanting the books to look in order again.", "平常最后一名工人签字下班后，考勤员会在表上画一道横线。云和杜师傅先看了前一个星期的两张干燥的表。洪水那天的表在一模一样的位置也有一道横线，却几乎没人签字。‘那一道是我在周末补的。’杜师傅说。考勤员当时不在，他记得自己只是想把账册重新整理得像样些。"],
            ["Yun put two slips of paper alongside the same line, one marked ‘normal shift’ and the other ‘record closed later’. Du looked from one to the other. ‘I'd have read it the other way myself,’ he said. He brought out a clean slip so she could write down his recollection while he was there to check it.", "云在同一道横线旁摆下两张纸条，一张写‘正常下班’，一张写‘后来结表’。杜师傅看看这张又看看那张。‘今天让我来认，我也会看错。’他说。他找出一张干净纸条，请云趁他还在，记下他当时做了什么，让他当面核对。"],
          ],
          proceed: {
            label: ["Mark the limits of the time sheet", "注明考勤表能证明到哪一步"],
            consequence: ["Yun takes the note without filling in the missing hours herself.", "云带走说明，把缺失的工时照原样留空。"],
          },
          decisionLead: ["Yun had put a mark on the draft timeline at seven. She asked Du to look at it before he left. From the other side of the table he read it as the end of the shift. Yun rubbed out the mark. When he saw her move to erase the time too, he held the edge of the page. ‘Keep seven. It's where we stop being able to follow the page.’", "云先前在时间表样稿的七点处画了一道。杜师傅临走前，她请他看看。他隔着桌子读了一遍，以为那一道表示下班。云把那道印擦掉，又要擦掉时间，杜师傅按住了纸边。‘七点留着。再往后，这张表就帮不了咱们了。’"],
          aftermath: ["Du found Yun an empty time sheet from the same pad. Together they folded it where the later line had been drawn. At his request, she left it open in the archive sleeve so a future reader would see the printed columns continue below the fold.", "杜师傅从同一本考勤册里找出一张空白表。他和云沿着后来画横线的位置折了一下。照他的意思，云把表摊开收进档案袋，让以后来看的人能看见，印好的格子其实一直延伸到折痕下面。"],
          outcomes: [
            [
              ["The town newsletter put the two accounts on the same page and printed the time sheet underneath. On the first proof, the caption still called the line at seven the end of the shift. Du took the proof to the editor and showed her where the signatures should have been.", "镇上的简报把两份讲述排在同一页，下方印了考勤表。第一张样稿的图注还把七点那道横线说成下班时间。杜师傅拿着样稿去找编辑，指给她看签名原本该写在哪里。"],
              ["The editor had already run off copies for the clinic. She and Du went there with a corrected stack. He waited at the counter while she pulled the first version from the rack.", "编辑已经给诊所印了一批。她和杜师傅带着改好的简报去了诊所。她从架上取下第一版时，杜师傅就在柜台边等着。"],
            ],
            [
              ["A retired timekeeper recognised the shape of the ruled line in the case. After reading the panel, she asked Du to show her the comparison sheet. She pointed to a column where the two of them used to mark a borrowed punch card.", "一位退休的考勤员认出了展柜里那道横线的样子。看完展板，她请杜师傅找出用来对照的表，指着其中一栏说，两人以前遇到借用打卡卡片的情况，就会在那里做记号。"],
              ["Du had forgotten that practice. They spent a morning adding a short guide to the columns. She left him her reading glasses when he said he wanted to finish the last page himself.", "杜师傅已经忘了这个做法。两人花了一上午，为每栏补上简短说明。杜师傅说最后一页想自己做完，她就把老花镜留给了他。"],
            ],
            [
              ["With the opening off, the archive let Du take the comparison sheets into a review session. A former mechanic remembered coming back into the mill through the loading door and asked whether anyone at that door would have had a sheet to sign.", "开幕推迟后，档案室让杜师傅带着几张对照用的考勤表去参加核对会。一位老机修工记得自己是从装卸门回厂的，便问那道门边当时有没有表可签。"],
              ["Du used a lunch break to visit the loading bay with him. They found the old clipboard hook on the wall inside the main entrance. The mechanic drew both doors for the next meeting and left the time of his return blank.", "杜师傅趁午休陪他去看装卸区。他们在正门内侧的墙上找到了从前挂写字夹的钩子。为了下次开会，机修工画出了两道门，自己回厂的时间那一栏仍空着。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Sit down with Fang again", "再和方姨坐下来谈谈"],
        consequence: ["Yun asks Fang how she wants her own account to be heard.", "云去问方姨，她想让别人怎样听见那段经历。"],
      },
      chapter: {
        title: ["Tea on the Back Step", "后门台阶上的一杯茶"],
        text: [
          ["Fang had taken her tea to the back step, where the exhibition crew left their muddy shoes. She was twisting the lid of the cup to find the opening. Yun started to explain how the sentence had reached the wall. Halfway through the explanation, she heard how much it sounded like a request for Fang to forgive her.", "方姨把茶端到了后门台阶上。布展的人把沾泥的鞋都留在这里。她正转着杯盖找喝水的小口。云开始解释那句话怎么上的墙，说到一半，听出自己倒像在求方姨原谅。"],
          ["‘Sit down if you're staying,’ Fang said. She shifted her cup to make room. ‘Your mother came to look for me the next morning. I had borrowed a blanket from her, and before I could give it back she asked how my daughter was. I remember that in the right order.’ Yun sat with her knees together. She had heard her mother talk about that flood a dozen times without once mentioning the blanket.", "‘你要待一会儿，就坐吧。’方姨说。她把杯子挪开，腾出地方。‘第二天早上，你妈来找我。我借了她一床毯子，还没来得及还，她就先问我闺女怎么样了。这个先后顺序我记得清楚。’云并着膝盖坐下来。她听妈妈说那场洪水少说也有十回，却没听她提过那床毯子。"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Read Fang's approved account aloud", "把方姨同意公开的话念给她听"],
            consequence: ["Fang hears how the words might sound in a room full of strangers.", "方姨听听这些话到了满屋陌生人耳中会是什么样。"],
          },
          hearing: [
            ["Yun took out a copy of the interview card and read it slowly. In her own voice, Fang's account of asking for help sounded sharper than she expected. She reached the end and looked up. Fang was rubbing the warm cup against the side of her thumb. ‘That's how I said it,’ she told Yun. ‘You can let me sound cross.’", "云拿出采访卡的复印件，慢慢念。说到方姨向人求助的地方，她听见自己念出来的语气比想象中更冲。她念完抬头，方姨正用温热的杯壁暖拇指。‘我当时就是这么说的。’她告诉云，‘听着有气也没关系。’"],
            ["Yun asked whether Fang wanted to hear Sun's card. Fang drank her tea first. When Yun got to the part about the cold children, Fang closed her eyes. ‘Oh, one of those children was her nephew,’ she said. She sat with the cup in both hands until Yun had finished.", "云问方姨想不想听孙姨那张卡。方姨先喝了一口茶。云念到两个冻坏了的孩子，方姨闭了闭眼。‘哦，其中一个是她外甥。’她说。她两手捧着杯子，坐在那里等云念完。"],
          ],
          proceed: {
            label: ["Keep Fang's words in her own order", "按方姨原来的顺序保留她的话"],
            consequence: ["Her account begins where she chose to begin, with the way home.", "她的叙述仍从她选的地方说起，也就是怎么回家。"],
          },
          decisionLead: ["Fang came back in with Yun and laid her card beside Sun's. She started to put one above the other, then brought them level. ‘People used to come here to ask for their wages,’ she said, looking across the workbench at the empty room. ‘If they read these out loud, I'd like them to get all the way to the end of each one.’", "方姨跟云回到屋里，把自己的卡片放到孙姨的旁边。她起先把一张摆在另一张上头，想了想，又把两张摆齐。‘以前大家到这儿来问工钱。’她隔着工作台望向空荡荡的屋子，‘要是有人把卡片念出来，我希望两张都能从头念到尾。’"],
          aftermath: ["Fang asked Yun to read the same card to her daughter a few days later. Yun got halfway through before Fang took the card from her. ‘I'll finish,’ she said, and turned her chair around so that they were facing each other.", "几天后，方姨请云把同一张卡上的话念给女儿听。云念到一半，方姨把卡片接过去。‘剩下的我来说。’她把椅子转过来，和女儿面对面坐着。"],
          outcomes: [
            [
              ["A volunteer reading the panel to a group started Fang's account at the towels. Fang asked her to try again from the first line. When she reached the request for a way across, someone at the back put a hand up and asked where the bridge had been.", "一位志愿者给一群参观者念展板，从方姨搬毛巾的地方念了起来。方姨请她从第一行再念一遍。念到找路过河的地方，后面有人举手问桥原来在哪儿。"],
              ["Fang spent the rest of the tour walking beside the volunteer. At the next stop she let the volunteer answer for herself, then pointed out the gate where the group could still see the canal.", "接下来参观时，方姨一直走在那位志愿者身边。到了下一站，她让志愿者自己回答问题，随后指给大家看，从哪道门还看得见运河。"],
            ],
            [
              ["After the Saturday opening, Fang heard a volunteer describe her account as something the staff were still checking. She offered to read the signed card to him in the office. Then she asked him to tell her which part had sounded uncertain to him.", "周六开幕后，方姨听见一位志愿者说，工作人员还在核实她的讲述。她提出到办公室把签过字的卡片念给他听，然后问他究竟是哪一段听起来没说准。"],
              ["He brought out his tour notes. With Fang beside him, he wrote that the panel dealt with what the paper records could show. On his next tour Fang heard him say the sentence from just outside the door.", "他拿出自己的讲解笔记。方姨坐在身边，看着他写下，展板说的是纸面记录能查到的事。下一场讲解时，方姨就在门外，听见他说了这句话。"],
            ],
            [
              ["At a later review session, a worker asked to hear Fang's account before reading his own. Fang read the signed card herself. When she finished, he crossed out the first sentence of his draft, which had begun with what everybody on the shift had wanted.", "后来又开核对会时，一位工友请先听听方姨的讲述，再念自己的稿子。方姨亲自念了签过字的卡片。她念完，他划掉了自己的第一句话，那句话开头说的是全班人当时都想怎样。"],
              ["They used the remaining time to go through his draft aloud. Fang missed her usual bus and let him walk with her to the next stop, where there was a seat.", "剩下的时间，两个人把他的稿子从头念了一遍。方姨错过了平常坐的那班车，便让他陪着走到下一站，那儿有座位。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Ask what the exhibit can leave private", "问问展览可以替她保留哪些私事"],
            consequence: ["Yun checks the boundary between Fang's public account and her family life.", "云弄清方姨愿意公开的事到哪里为止。"],
          },
          hearing: [
            ["Fang brought the cup up to her mouth without drinking. ‘People always ask who my daughter was with that night,’ she said. ‘She'd made an arrangement herself, with an older girl from next door. My daughter still hears my voice on the telephone when she talks about it.’ She shook her head at Yun's notebook. Yun put it away.", "方姨把杯子举到嘴边，没有喝。‘大家老问我女儿那晚跟谁在一起。’她说，‘她自己找了隔壁一个大一点的女孩作伴。现在说起那晚，她还记得我在电话里的声音。’她看到云的笔记本，摇摇头。云把本子收了起来。"],
            ["‘You may say I needed a way home,’ Fang went on. ‘My daughter can tell her own story if she ever wants to.’ Someone opened the back door, felt the wind, and shut it again. Yun sat with her hands empty until Fang wanted to speak about something else.", "‘你可以写，我得想办法回家。’方姨接着说，‘我闺女的事，她哪天想讲，就自己讲。’有人打开后门，被风一吹，又把门关上了。云两手空空地坐着，直到方姨想说点别的。"],
          ],
          proceed: {
            label: ["Return with only the approved card", "只带走方姨同意公开的采访卡"],
            consequence: ["Yun can show the approved account without recording the family story.", "云可以用已经确认的说法，方姨家里的事就留在台阶上。"],
          },
          decisionLead: ["Back at the workbench, Yun lifted the signed card to make a copy for the layout. Fang stopped her with a finger on the card. ‘If anyone asks you about my daughter, come and find me,’ she said. Yun asked Fang how she would like to be reached. At the desk, she wrote the answer on a separate contact slip and put it away in the drawer.", "回到工作台旁，云拿起签过字的卡片，准备复印一张排版。方姨伸出一根手指按住卡片。‘要是有人向你打听我闺女，就来找我。’她说。云问方姨怎么联系她方便，走到书桌边，另填了一张联系卡，收进抽屉里。"],
          aftermath: ["When Fang's daughter came to see the mill the next week, she asked Yun what her mother had said. Yun showed her the signed card. She read it all the way through before asking a different question, one she took out to the back step with her mother.", "下个星期，方姨的女儿来看旧厂房，问云妈妈都说了些什么。云把签过字的卡片拿给她。她从头读到尾，接着有了另一个问题，便拉上妈妈，到后门台阶上去问。"],
          outcomes: [
            [
              ["When the local paper asked for a family photograph to go with the two accounts, Yun brought the request to Fang. Fang chose a picture of herself at the mill taken before she had children. She wrote the year on the back and asked for the original back by Friday.", "本地报纸想给两份讲述配一张家庭照片，云把这个请求转达给方姨。方姨选了一张自己还没生孩子时在厂里拍的照片。她在背面写上年份，请他们星期五前把原件还给她。"],
              ["The paper sent her the page before it went to press. She rang the editor herself to correct the name of her workroom. When the photograph came back, she put the clipping in the same envelope.", "报纸付印前把那一版发给她看。她亲自打电话给编辑，订正了车间的名字。照片还回来时，她把剪报也放进了同一个信封。"],
            ],
            [
              ["A visitor who had read the dates on the wall brought an unsigned note to the desk asking Yun to arrange an interview with Fang's daughter. Yun took the note to Fang by the agreed route. Fang asked her to close the request there.", "有位参观者看完墙上的日期，给服务台留了张没署名的纸条，请云安排采访方姨的女儿。云照约定联系了方姨，把纸条交给她。方姨请云到她这儿为止。"],
              ["Fang later brought the desk a short statement of her own about where she had asked to cross. She offered it for the reading folder and took a copy home so she would remember exactly what she had given them.", "后来方姨自己写了一小段，说明她是在什么地方问怎么过河的。她让服务台把它放进供人查阅的文件夹，自己也拿了一份回家，好记得清楚交出去的是哪些话。"],
            ],
            [
              ["When Yun prepared papers for the wider review, Fang asked to see the pack first. It contained only the approved card, but a prompt in the margin asked for details about children at home. Fang asked Yun to replace it with a question about the ways people tried to leave.", "云为扩大核对范围准备材料时，方姨请她先把整份材料拿来看。材料里只有那张经过同意的采访卡，但页边有个问题，想问家里孩子的细节。方姨请云改问工人当时试过哪些办法离开。"],
              ["Fang came early to help put the revised sheets out. She kept one back for a former workmate who could come only after closing her shop and offered to read it with her over supper.", "方姨提早到场，帮着摆好改过的材料。她特意留了一份给一位要关了店才能来的老工友，说可以吃晚饭时陪她一起看。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Walk the road to the old footbridge", "走一趟去旧人行桥的路"],
        consequence: ["Yun asks her father to show her the route home the workers would have had.", "云请父亲带她走走工人那晚可能走的回家路。"],
      },
      chapter: {
        title: ["The Other Bank", "对岸"],
        text: [
          ["Her father did not ask why she had taken the panel down. At the gate he turned toward the canal and stepped down onto the worn edge of the pavement. ‘The east footbridge came out here,’ he said. There was a new concrete bridge almost in the same place. A woman crossed it with a shopping bag in each hand. The water underneath looked low enough to step over.", "父亲没问她为什么取下了展板。到了大门口，他转向运河，踩到人行道磨旧的边沿。‘东边那座人行桥，从这里上去。’他说。几乎是原来的位置，现在盖着一座水泥桥。一个女人两手提着购物袋走过桥。桥下的水低得像是一脚就能跨过去。"],
          ["‘There was a road bridge too?’ Yun asked. Her father pointed upstream, beyond the roofs. Sun's brother had a van on the mill side and could offer a lift in one direction. That got people away from the water. ‘I didn't know a way across to Fang's street. I told her to wait,’ he said. A bicycle bell rang behind them, and they moved aside. ‘At the time I thought I'd have something to offer her in five minutes.’", "‘还有一座车走的桥吧？’云问。父亲指向上游，越过一片屋顶。孙姨的弟弟那晚把面包车停在厂这边，能把人往一个方向送，先离开水边。‘我不知道怎么才能过河到方姨住的那条街，就让她等。’他说。身后响了一声自行车铃，两人往边上让了让。‘那时候我还以为，再等五分钟，我兴许就能给她想个办法。’"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Compare the routes on the old street map", "对照旧街道图，看看两条路"],
            consequence: ["Yun checks the route against the landmarks her father remembers.", "云把地图上的路和父亲记得的地方对起来。"],
          },
          hearing: [
            ["Yun opened a photograph of the old street map on her phone. Her father tried to point to the road bridge without touching the glass. ‘Here,’ he said. Then he noticed the name of a shop that had moved. He drew his hand back. ‘Wait. That's where it is now.’ They worked from the mill gate again, using the canal bend that had stayed in place.", "云打开手机里那张旧街道图的照片。父亲想指给她看车走的桥，手指悬在玻璃上方。‘这里。’他说。随即，他看见一家搬过家的店名，把手指收了回来。‘等等，那是现在的位置。’他们从工厂大门重新找，拿位置没变的河湾做参照。"],
            ["The old road bridge lay beyond a low stretch of ground. A photograph from the dated flood record showed it closed that evening. Yun saved a copy of the map with its date visible. Through the picture on the phone she could see how little of her father's memory had to move before the way home changed for somebody.", "旧公路桥前有一片低洼地。水灾档案里有张标明日期的照片，拍下了桥在当天晚上关闭的样子。云存下一份看得见日期的地图。隔着手机上的那张图，她明白了父亲记忆里只消错开一点点，当年有个人回家的路就变了。"],
          ],
          proceed: {
            label: ["Take the dated map back to the mill", "把标明年代的地图带回厂里"],
            consequence: ["Yun can show where the crossings were when the flood occurred.", "云可以指给人看，洪水那年过河的地方分别在哪儿。"],
          },
          decisionLead: ["Back in the mill, Yun checked the caption under a photograph of the gate. It referred to ‘the way across’ as though there had been only one. She printed the old map from her phone. Her father asked her to mark the gate first. From there, each crossing had its own length of road. Yun wrote the map's year on a fresh label and laid the print beside the proofs.", "回到厂里，云看了看大门照片下的说明。上面写着‘过河的路’，读起来像只有一条。她把手机里的旧地图打印出来。父亲请她先标出厂门。从那里出发，去每一处渡河的地方，都还各有一段路。云找了张新标签，写上地图的年份，把印出来的地图放在几份样稿旁。"],
          resolution: {
            index: 1,
            choice: {
              label: ["Print the confirmed record and show the old crossings", "印出已查实的记录，标出当年的渡河处"],
              consequence: ["The exhibition opens on Saturday with the dated map beside the record, so visitors can ask about individual crossings.", "展览星期六开放。标明年代的地图就放在展板旁，参观者可以指着地图问每处怎么过河。"],
            },
          },
          aftermath: ["Her father came back to the bridge with her the next weekend. This time he took an old map of his own. It had been folded into eight squares, and he could still find the canal bend by moving his hand to the bottom left before he opened it.", "下个周末，父亲又和她回到桥边。这一回，他带了自己的一张旧地图。图被折成八格，还没打开，他就把手移到左下角，知道河湾在那里。"],
          outcomes: [
            [
              ["After the exhibition opened, Yun's father took a copy of the dated map to the bus stop. A neighbour who had read both accounts showed him how she used to get home from the late shift. Her finger went along a lane that her family had reached through a private yard.", "展览开幕后，云的父亲带着一张标有年代的地图去了公交站。一位读过两份讲述的邻居指给他看，自己从前下晚班怎么回家。她的手指沿着一条小巷移过去，她家当时得穿过一户人家的院子才能走上那条巷子。"],
              ["They took the map back to Yun. Her father asked her to make a separate copy for school visits. On it he traced the lane in pencil and wrote whose permission had made that shortcut possible.", "两个人带着地图回去找云。父亲请她另印一份，留给来参观的学生。他用铅笔在上面描出小巷，又写明当年是哪家人肯借道，这条近路才走得通。"],
            ],
            [
              ["A visitor brought the current street plan to the desk after seeing the crossings beside the panel. He had been looking for the old approach in the wrong place. Yun's father set the two maps against the window and lined them up using the mill chimney.", "一位参观者在展板旁看过几个渡河处后，拿着现在的街道图来找服务台。他一直找错了通往旧桥的路。云的父亲把两张图按在窗上，对着厂里的烟囱把它们叠齐。"],
              ["The visitor had come to town to photograph the route his mother used to take. Yun's father lent him the old map for the afternoon and met him at the gate afterward to see what was left of the approach.", "那人到镇上是为了拍下母亲从前走的那条路。云的父亲把旧地图借给他用了一下午，后来又约在厂门见面，看看通桥的那一段还剩下什么。"],
            ],
            [
              ["During the postponement, Yun's father took the dated map to a former road worker who could no longer walk to the canal. The man used the handle of a teaspoon to point out where a culvert passed beneath the road. It was too small to appear on the map.", "延期期间，云的父亲带着标有年代的地图去看一位已走不到运河边的老养路工。老人用茶匙柄指给他看，路底下的涵洞在哪儿。涵洞太小，地图上没画出来。"],
              ["Her father went back the next day with a photograph of the stone opening. The man turned it until the road ran the way he knew it, and Yun's father wrote his directions on a copy for the review table.", "父亲第二天带着石砌洞口的照片又去了一趟。老人把照片转了个方向，让路和记忆里朝向一致。云的父亲把他指的走法写在一张地图副本上，留着核对时用。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Ask what he meant by volunteering", "问父亲当时为什么写‘自愿’"],
            consequence: ["Yun asks about the words he put on the letter after the flood.", "云问起父亲在水灾后写进信里的那句话。"],
          },
          hearing: [
            ["‘The mill owed people for their time,’ her father said. ‘It couldn't pay.’ He kept watching the new bridge as he spoke. ‘The allowance came out of the town's relief fund. I wrote the letter to get the hours counted there.’ Yun asked whether he would have read the sentence aloud to Fang. He drew a short breath, as if she had found the place on his knee where it hurt.", "‘厂里欠大家工钱。’父亲说，‘发不出来。’他说话时始终望着新桥。‘那笔补贴从镇上的救灾经费里出。我写信，是为了把这几个小时算进去。’云问他，要是方姨就在跟前，他会不会把那句话念给她听。父亲急促地吸了口气，仿佛她摸到了他膝盖最疼的地方。"],
            ["‘I should have asked her first,’ he said. He took a step toward the bridge, then turned back toward the mill. ‘If you put anything about the letter on the wall, let people know who wrote it.’ Yun said that he had written ‘volunteered’. She was the one who had added ‘every worker’ and made ‘freely’ the largest word in the room. For a while they walked back in silence.", "‘应该先问过她的。’他说。他往桥边迈了一步，又转身朝工厂走。‘你要在墙上提到那封信，就写清楚是谁写的。’云说，信上是写了‘自愿’，但‘所有工人’是她加的，把‘自愿’排成全屋最大的字，也是她做的。接下来有一段路，两个人都没说话。"],
          ],
          proceed: {
            label: ["Take responsibility for the new wording", "为自己添上的字负责"],
            consequence: ["Yun prepares to explain which words belonged to the letter and which to her draft.", "云准备说清楚哪些话出自父亲的信，哪些是她写进样稿的。"],
          },
          decisionLead: ["At the mill door her father waited while Yun showed him the old draft. He put a finger on the large word and asked where her name would go. At the workbench Yun drew a line through the word and wrote her initials beside the change. She left the pen there for Ms. Ren.", "到了厂门口，父亲停下来，等云拿出那份旧样稿给他看。他把手指按在那两个大字上，问她的名字会签在哪里。到了工作台前，云划掉那两个字，在改过的地方旁边签下姓名缩写，把笔留在那儿给任老师。"],
          aftermath: ["The next time Yun and her father went for a walk by themselves, he asked whether anyone would want to read the whole letter. The two of them borrowed a scanner at the library. Yun held the paper flat until the final line appeared, a request for payment with her father's name below it.", "后来父女俩单独出门散步，父亲问云，有没有人会想读完整的信。两个人去图书馆借了扫描仪。云按住纸页，直到最后一行显出来。那一行请镇上发放补贴，下面是父亲的名字。"],
          outcomes: [
            [
              ["Sun's brother asked Yun's father if the letter had used the same word for everyone. He had just read his sister's account on the wall. Yun's father brought him a copy of the whole letter and waited while he read down to the request for pay.", "孙姨的弟弟刚读完墙上姐姐的讲述，就问云的父亲，那封信里是不是用同一个词说所有工人。云的父亲给他拿来整封信的复印件，等他读到请求发钱的地方。"],
              ["The next time the two men met, Sun's brother brought a shopping bag and asked for a second copy for his sister. Yun's father folded two sheets into the bag and went with him as far as her door.", "两人再碰面时，孙姨的弟弟拎着个购物袋来，说要再带一份给姐姐。云的父亲把那两页纸折好放进袋里，陪他走到了孙姨家门口。"],
            ],
            [
              ["The records panel sent a visitor looking for Yun's father to ask how the relief application had been worded. At the desk, her father showed him the full letter. When he came to the sentence Yun had once quoted, he read the next one as well.", "有人看了记录展板，来找云的父亲打听救灾补贴申请当时是怎么写的。父亲在服务台把整封信给他看。念到云从前引用的那句时，他把下一句也念了出来。"],
              ["That evening he asked Yun for a printed copy to keep at home. He wanted to have the dates and the wording in front of him the next time a former worker rang to ask him about the payment.", "那天晚上，他请云印一份给他放在家里。下次再有老工友打电话问那笔钱，他想把日期和原话都摆在眼前。"],
            ],
            [
              ["Yun's father laid the whole letter on the table at the wider review. A former worker asked him to mark the sentence the town had needed in order to release the money. He set his pencil down and said he remembered what he'd been trying to get done, but would have to check what the town had actually required.", "扩大核对范围后，云的父亲把整封信放到会上。一个老工友请他标出镇上凭哪句话才肯拨钱。他放下铅笔，说自己记得当时想办成什么事，至于镇上究竟有什么要求，还得再查。"],
              ["He used the extra week to request the original application form. While he waited, he returned to the table to answer questions about his own signature, leaving the space beside the town's stamp open.", "他趁多出来的这一周申请查阅原始表格。等回音的时候，他又来会上回答有关自己签字的问题。镇政府印章旁边的位置，他暂且留着。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Go to the print shop with the draft", "带着样稿去印刷店"],
        consequence: ["Yun checks what a reader will see first and what the shop can still change.", "云去看看读者第一眼会读到什么，印刷店还来得及改什么。"],
      },
      chapter: {
        title: ["On the Counter", "柜台上的样稿"],
        text: [
          ["Jun had her order open on his screen, waiting for her signature. When Yun came in, he sent a restaurant menu to the printer and got up to meet her. ‘There,’ he said. ‘They'll have their dumplings first.’ Then he looked at the red line through the large word on her proof. His smile went away. ‘Does the rest fit?’", "阿俊的电脑上开着她的印刷订单，就等她签字。云一进店，他先印上一家餐馆的菜单，这才起身。‘好啦。’他说，‘先上他们家的饺子。’接着他看见样稿上那两个大字被红笔划掉了。笑容从他脸上收了起来。‘剩下那些还能用吗？’"],
          ["Yun spread out the copy beside the till. The title was still sitting over a photograph of towels hanging to dry after the flood. She had always imagined a visitor standing at that spot for a whole minute. Jun stepped through the real door and back to the counter. ‘That's twelve seconds if I've got a child with me,’ he said. ‘Which sentence should I take home?’", "云把样稿摊在收银机旁。标题还在原来的位置，下面是一张洪水过后晾毛巾的照片。云总想着，参观的人至少会在照片前站上一分钟。阿俊走出店门，再走回柜台。‘要是我带着孩子，最多十二秒。’他说，‘哪句话该让我带回家？’"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Test the two accounts at reading distance", "退到参观者的位置试读两份说法"],
            consequence: ["Yun checks how titles and type affect how much each speaker is heard.", "云看看标题和字号会怎样影响读者对两个人的注意。"],
          },
          hearing: [
            ["Jun put rough copies of the two interview cards on either side of the photograph and asked Yun to step back. In the left-hand box, Sun's account made two neat lines. Fang's account needed three, and the last line had shrunk to fit. Yun could see Sun's whole statement before she could make out Fang's name.", "阿俊把两份采访卡的试印稿贴在照片两边，让云往后退。左边框里，孙姨的话正好两行。方姨的话要占三行，最后一行为了塞进框里，缩小了字号。云一眼就能读完孙姨的话，却连方姨的名字也没看清。"],
            ["‘We can widen both boxes,’ Yun said. Jun reached for a ruler, then turned the photograph over. Without it, both cards had plenty of space. They looked at the blank back of the photograph for a while. ‘People like that picture,’ he said. Yun picked it up and put it in the sleeve for prints that could go on the side wall.", "‘我们可以把两个框都加宽。’云说。阿俊伸手去拿尺子，又把照片翻了个面。少了这张照片，两张卡的地方都很充裕。他们望了一会儿照片空白的背面。‘大家喜欢这张照片。’他说。云拿起来，把它收进装照片的套子里，这一套可以挂到侧墙。"],
          ],
          proceed: {
            label: ["Return with room for either voice", "带着能让两种声音都被看见的版面回去"],
            consequence: ["Yun has space for both accounts at the same size if they use them.", "如果采用两份采访，云可以把它们排成一样大的字。"],
          },
          decisionLead: ["Jun sent Yun back with a proof wide enough for both cards. She propped it against the workbench and asked a caretaker carrying a box to read it from where he stood. He read Sun's first, then stopped to set down the box. As he went back to Fang's card he asked whether the women had been working at the same table. Yun moved their shared shift date above both accounts.", "阿俊给云带回一张样稿，两张卡片都摆得下。她把样稿靠在工作台边，请一个抱着箱子的看门人站在原地读读看。他先读了孙姨那份，停下来放下箱子。再读方姨那份时，他问两个女工当时是不是在同一张桌子边干活。云把她们上晚班的日期提到两份讲述上方。"],
          resolution: {
            index: 0,
            choice: {
              label: ["Print both accounts at the same size", "用一样大的字印出两份讲述"],
              consequence: ["The exhibition opens on Saturday with enough space to read both accounts. The photograph goes on the side wall.", "展览星期六开放。展板给两份讲述都留足了阅读的空间，照片挂到侧墙上。"],
            },
          },
          aftermath: ["Jun saved the rough proof with the two sizes of type. A week later he showed it to a volunteer who was making signs for the clinic. He asked her to stand by the door and tell him which line she could read. Yun watched the volunteer walk backward until the little line vanished.", "阿俊留下了那张有两种字号的试印稿。一周后，一位志愿者来给诊所做指示牌，他把样稿给她看，请她站到门边，说说自己能读到哪一行。云看着那位志愿者往后退，直到小字看不见了。"],
          outcomes: [
            [
              ["Jun found that a visitor seated by the door could read both headings but lost the bottom line of each account behind the people standing in front. He borrowed the chair for a moment and asked Yun to watch from it while he moved the rope back.", "阿俊发现，坐在门边的参观者能看见两个标题，可前面一站人，两份讲述的最后一行都会被挡住。他借那把椅子用了一会儿，请云坐下看着，自己把隔离绳往后挪。"],
              ["The new position took up part of the entrance to the side room. Jun spent the next morning helping the caretaker shift a case so the passage would be wide enough again.", "绳子挪过之后，占了侧厅入口的一块地方。第二天上午，阿俊帮看门人挪了一个展柜，把过道重新让宽。"],
            ],
            [
              ["From the doorway, Jun could read the dates immediately. He asked a visitor following a grandchild across the room to tell him where the panel qualified those dates. She had to come back from the other end to find the line.", "阿俊在门口一眼就能读清日期。他请一位跟着孙辈穿过展厅的参观者指给他看，展板在哪儿说了光凭这些日期能知道多少。她从展厅另一头走回来，才找到那一行。"],
              ["Jun tried the same distance at the shop before setting an extra card for the desk. Ms. Ren asked for ten copies. They went into the folders guides could carry when they were showing people round.", "阿俊回店里按同样的距离又试了一遍，才为服务台另排了一张说明卡。任老师要了十份，放进讲解员带着走的文件夹里。"],
            ],
            [
              ["For the wider review Jun propped the equal-size proof on a stand and handed out ordinary paper copies as well. One worker stayed at the back until Jun offered her a copy she could bring closer. She found a place name she wanted Yun to check before the next proof.", "扩大核对范围后，阿俊把同样字号的试印稿立在架子上，也发了普通的纸质副本。一位女工一直站在后排，直到阿俊递给她一张可以凑近看的副本。她发现有个地名，想让云在出下一稿前核对一下。"],
              ["Jun asked her to come by the shop once the spelling had been checked. She read the amended line at the counter, then helped him decide how far apart to put the places on a small reference map.", "地名核实后，阿俊请她到店里来一趟。她在柜台边读过改好的那一行，又帮他定了几处地名在小参考图上该隔多远。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Check what it costs to stop the print run", "问清停印要付出什么代价"],
            consequence: ["Yun finds out who is waiting for the job and what the town has already spent.", "云问清有哪些人在等这批活，镇上又已经花了哪些钱。"],
          },
          hearing: [
            ["Jun took out the order form. The board had been cut to fit an old doorway and could be saved for a later print. The installers had already set aside Saturday morning, and the town would pay for that booking. ‘They turned down another job,’ he said. Yun recognised the signature of a woman who had helped carry cases out of the storeroom that morning.", "阿俊拿出订单。板材已经裁成一道老门的尺寸，可以留着以后再印。安装人员早已把星期六上午空了出来，这笔预约费镇上还是得付。‘他们为这推了另一单活。’他说。云认出了订单上那个女人的签名。早上，她还帮忙从储藏室搬了几口箱子。"],
            ["Jun looked at the menu going through his machine. ‘You can still send me one good page by six.’ He waited until she had folded the order form. ‘If there isn't one, tell us early. It's better to hear what happened from the person who made the decision.’", "阿俊看着菜单从机器里出来。‘六点前你还能发来一张能用的。’他等她把订单折好，又说，‘真赶不出来，也早点告诉我们。出了什么事，最好由作决定的人亲口来说。’"],
          ],
          proceed: {
            label: ["Take the real costs to Ms. Ren", "把实际要付的代价告诉任老师"],
            consequence: ["Yun knows what the installers and the town have already committed.", "云知道安装人员已经留出了时间，镇上也已担下这笔开销。"],
          },
          decisionLead: ["Yun set the folded order form on the workbench and found the contact number for the woman from the storeroom. Next to it was an instruction to use the side door before the public arrived. If they put off the opening, she would have to call the crew before they set out. She put the print shop and the installers at the top of her list.", "云把折好的订单放到工作台上，找到了早上在储藏室遇见的那位女工的号码。号码旁边有条提醒，说要在参观者到来之前从侧门进。要是推迟开幕，就得赶在安装人员出门前打电话。她把印刷店和安装人员排在名单最前面。"],
          aftermath: ["When the installers were next working at the mill, Yun went to thank them. The woman from the storeroom asked her to take one end of a flat board before they talked. They carried it out together, and Yun explained what had taken her so long to sign a single page.", "安装人员下一次来厂里干活时，云特地上去道谢。储藏室里碰到的那位女人请她先抬一块平板的另一头，边走边说。两个人一起把板抬出去。云一路讲，为什么签一页纸，花了她那么长时间。"],
          outcomes: [
            [
              ["The installer from the storeroom had matched the support brackets to the board cut for Saturday. When she saw the equal accounts, she lowered the board by one hole so the bottom of both would clear the rail. Yun helped her lift it again while she checked the change.", "储藏室遇见的那位安装女工已经给星期六用的板材配好了支架。看到并排的两份讲述后，她把板往下调了一个孔位，好让两篇的末尾都避开横杆。她查看效果时，云帮她托住了板。"],
              ["One mounting hole was now visible. The installer came back after the first tour with a plug cut from a scrap of the same wood and showed Yun how to tap it in without leaving a mark.", "这样一来原先的安装孔露出了一个。第一批参观者走后，女工带着从同种木料的边角上削下的小塞子回来，教云怎么把它敲进去又不留下印子。"],
            ],
            [
              ["When Yun sent the shorter records panel, the installer rang to check that it still used the full board. She had packed the brackets to fit the doorway already. Yun confirmed the size with Jun, and the crew set off with the load they had prepared.", "云发去文字较短的记录展板时，安装女工打来电话，确认是不是仍用整块板。她已经按门洞的尺寸装好了支架。云跟阿俊核实了大小，安装队就带着备好的东西出了门。"],
              ["They finished early enough for the installer to see her sister's first visit. When a service desk volunteer asked where to check the board's dates, she remembered which folder Yun had carried in and went with him to look.", "他们完工得早，女工赶上了姐姐第一次来参观。服务台一位志愿者问去哪里核对展板上的日期，她记得云进门时拿的是哪个文件夹，就陪他去找。"],
            ],
            [
              ["Yun reached the installer before she loaded the van. The Saturday booking would still be paid, but the crew had promised to have a hoist back across town that afternoon. Yun helped find someone at the mill who could take delivery of the cut board for storage.", "安装女工还没开始装车，云就联系上了她。星期六的预约费照付，可安装队答应了当天下午把升降机送回城另一头。云帮忙在厂里找了个人，接收已经裁好的板材，先存起来。"],
              ["When there was a new date, the original crew could offer only two people. The woman came to measure the side door in advance. Yun set aside the morning to clear a path and to be there when the other two hands were needed.", "新日期定下后，原来的安装队只能派出两个人。那位女工提前来量了侧门。云把那天上午空了出来，先清出一条路，到需要搭把手时也好在场。"],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ["A Second Reading", "再读一遍"],
  decision: {
    title: ["The Proof on the Workbench", "工作台上的样稿"],
    text: [
      ["At twenty to six on Friday, Ms. Ren found Yun by the workbench. She had put a bus schedule beside the proofs. On Saturday, people would be coming from the mill estate, including Sun's brother. He had arranged the journey with three former workers who rarely left home. Ms. Ren pressed a fold out of the schedule with the heel of her hand. ‘If we delay, we ought to call everyone we have a number for tonight.’", "星期五，离六点还有二十分钟，任老师在工作台旁找到了云。她把一张公交时刻表放在几份样稿边上。星期六，厂里的家属区会有人来看展，包括孙姨的弟弟。他已经约好和三个如今很少出门的老工友一起来。任老师用掌根压平时刻表上的折痕。‘如果延期，今晚有号码的都该打个电话。’"],
      ["One version could give Sun and Fang equal space, using the two accounts they had authorised. A second could give the confirmed dates and the later payment, and state plainly that the records could not establish who could have left or why those who stayed did so. That would keep Saturday but leave both women's words on the table. Or the town could delay the whole exhibition, invite more former workers to check the central panel, and lose its opening date and the money already promised for Saturday's installation.", "第一版可以让孙姨和方姨各占同样的篇幅，用两个人已经同意公开的说法。第二版可以写查证过的日期和后来发的钱，也写清楚，现有记录无法确定谁当时有办法离开，留下的人又是为什么留下。这么做还能如期开放，却得把两位女工说过的话暂时留在桌上。镇上也可以推迟整个展览，请更多老工人来核对这块主要展板，同时放弃原定开幕日，照付已经约好的星期六安装费。"],
      ["Yun heard her father's uneven step in the corridor. It went past the door. Ms. Ren waited with her hand on the workbench. ‘It's your recommendation, and the signature is mine as well as yours,’ she said. Yun thought about what a person she had never met might repeat at a kitchen table after seeing the exhibition. She picked up the proof again.", "云听见父亲一轻一重的脚步从走廊里经过，走过门口，没有停下。任老师把手搭在工作台上等着。‘由你提议，我和你一起签字。’她说。云想，一个素不相识的人看完展览，回家在饭桌上会把哪一句转述给家人听。她重新拿起样稿。"],
    ],
  },
  resolutions: [
    {
      label: ["Give both accounts a place on the wall", "让两个人的说法都上墙"],
      consequence: ["The exhibition opens on Saturday with Sun and Fang speaking for themselves.", "展览星期六如期开幕，由孙姨和方姨各自讲述自己的经历。"],
    },
    {
      label: ["Print the confirmed record and its limits", "印出已经查实的记录，也注明它的局限"],
      consequence: ["The exhibition opens on Saturday with a panel that marks what the records leave unanswered.", "展览星期六如期开幕，展板写明现有记录还有哪些问题答不了。"],
    },
    {
      label: ["Postpone the opening for a wider review", "推迟开幕，请更多当事人来核对"],
      consequence: ["The town gives up the date and pays the booking while former workers review the panel.", "镇上放弃原定日期，照付预约费，请老工人来核对展板。"],
    },
  ],
  endings: [
    [
      {
        title: ["A Sum at the Bottom", "账页底下那笔钱"],
        text: [
          ["On Saturday, a man with a cap read both accounts, then bent over the glass case displaying a copy of the payroll. He asked whether Fang had been paid for staying. Yun showed him the later payment for the crew and told him that the surviving record could not settle the details of what every individual had received. He took off his cap. ‘I thought I knew which question I was asking,’ he said.", "星期六，一个戴鸭舌帽的男人读了两份讲述，又弯腰去看玻璃柜里的工资表复印件。他问，方姨留下做工，拿到钱了吗？云把后来发给当班工人的那笔钱指给他看，告诉他，留下来的账目查不到每个人究竟拿了多少。他摘下帽子。‘我还以为自己明白在问什么。’他说。"],
          ["Du had been standing by the old time clock. He came over and asked the man what he remembered. ‘The money came late,’ the man said. ‘I remember that because the woman I owed for coal knocked twice before it came.’ Du turned his head toward Yun. She dropped her hand, which had been reaching for a pencil, and asked the man whether she could write that down.", "杜师傅原本站在旧打卡钟旁，走过来问男人自己还记得什么。‘钱来得晚。’男人说，‘我欠着煤钱，卖煤的女人上门敲过两次，钱才到手。所以我记得。’杜师傅转头看云。云本来已经伸手去找铅笔，手又放下来，先问男人这件事能不能记。"],
          ["The man thought about it long enough for the next people to come and go. He gave her his name, but asked her to keep the visit about the coal out of the exhibition for now. Yun took him to the desk. Behind them, Du stayed beside the pay sheet. He was explaining to someone else how long three weeks could be.", "男人想了好一阵，后面来参观的人已经走过一拨。他把名字告诉了云，却请她暂时别把人来催煤钱的事放进展览。云领他到桌前。身后，杜师傅还守在工资表边，跟另一个人说起，三个星期可以有多长。"],
        ],
      },
      {
        title: ["A Name in Pencil", "铅笔写的名字"],
        text: [
          ["A former weaver read the dates twice on Saturday and put a finger against the line about the later payment. She asked Yun for a pencil. At the desk she started filling in the contact form with her married name. Then she drew a careful line through it and wrote the name she had used at the mill. ‘That's how Du will know which one I am.’", "星期六，一个从前的织工把展板上的日期读了两遍，手指放到后来发钱的那行。她问云借一支铅笔。到了桌边，她刚在联系表上写下婚后用的名字，又小心划掉，换成自己在厂里用过的那个。‘这样杜师傅才知道我是哪一个。’"],
          ["She could remember being paid, but she needed to talk to her sister to work out when. Yun asked whether she wanted her memory included somewhere. The woman put the pencil down. ‘First I want the date,’ she said. ‘I can do the rest after I've got the date.’ Yun gave her a copy of the contact form and showed her the note about the gaps in the record.", "她记得自己拿到了钱，但要和姐姐商量过，才想得起来是什么时候。云问她愿不愿意把这段记忆也列进去。女人把铅笔放下。‘我先要弄清是哪天。’她说，‘有了日期，我再想剩下的。’云给她一份联系表，指给她看展板上关于记录缺漏的说明。"],
          ["At closing time, Yun found the pencil on the glass case, balanced just short of the edge. She carried it back to the desk instead of putting it in her bag. The woman had said she would return on Monday. Yun sharpened the pencil and left it next to the forms.", "闭馆时，云在玻璃柜上找到了那支铅笔，稳稳停在离柜沿一点点的地方。她把它拿回桌上。那位女工说过，星期一会再来。云把铅笔削好，搁在表格旁。"],
        ],
      },
      {
        title: ["The Borrowed Envelopes", "借来的工资袋"],
        text: [
          ["On the Saturday they had meant to open, Du came in with three empty pay envelopes. He had borrowed them from former workers who had kept them in sewing boxes and cupboards. ‘I went round to explain why the door was shut,’ he said. ‘They wanted to know whether these would help.’ One envelope had been used to work out the price of a child's winter shoes.", "原定开幕的那个星期六，杜师傅带来了三个空工资袋，是从几位老工人那里借来的。那些纸袋一直收在线盒和橱柜里。‘我挨家去说，为什么门没开。’他说，‘他们想知道这些能不能帮上忙。’其中一个工资袋上，还算过给孩子买冬鞋要花多少钱。"],
          ["Yun set the envelopes beside copies of the payroll. The notes on the backs let her match one of them to a later pay period. She set the other two to one side. Du tilted his head at the sum for the shoes. ‘Better leave that out of the photograph,’ he said. Yun found a sheet of plain paper, covered the calculation and made a copy for the owner to approve.", "云把纸袋摆到工资表复印件旁。借着背面的字，她能确认其中一个属于后来的一次发薪，就先把另外两个放到一边。杜师傅歪头看了看算鞋价的那几笔。‘这个还是别拍进去吧。’他说。云找了张白纸盖住算式，拍了一张，准备先请纸袋的主人过目。"],
          ["As Du sorted the envelopes, someone returned Yun's call from the night before. He'd already bought a ticket when he got her message. He wanted the new date, and Yun still had no date to give him. She kept the line open while he took the ticket out of his coat to see whether he could change it.", "杜师傅整理工资袋时，有人回了云前一晚的电话。他听到留言的时候，车票已经买了。他问改到了哪天，云还给不出日期。她没有挂电话，等对方从外套里掏出车票，看看还能不能改签。"],
        ],
      },
    ],
    [
      {
        title: ["Visitors Between Them", "站在两人之间的参观者"],
        text: [
          ["Sun and Fang arrived from opposite ends of the room and met in front of the new panel. There were people between them at first. When the visitors moved on, Sun leaned forward to read Fang's account. ‘I thought you used the road bridge,’ she said. A child with a juice box stopped so close to her that she had to move one foot.", "孙姨和方姨各从展厅一头走来，在新展板前碰面。起初两人之间还站着几位参观者。人散开后，孙姨往前倾，读了方姨的话。‘我还以为你从公路桥过去了。’她说。一个拿果汁盒的孩子正停在她近旁，她只好挪开一只脚。"],
          ["‘I asked for a way across that night,’ Fang said. Sun gripped the strap of her bag. ‘I could have asked my brother about a route,’ she began. Fang turned to look at her. ‘Would he have known one?’ Sun's mouth stayed open for a moment. Then she lowered her bag to the floor and said she had never taken that road in a flood.", "‘我那晚上问过，有没有办法过去。’方姨说。孙姨攥住包带。‘我那时可以问问我弟，有没有路能走……’方姨转过脸。‘他知道吗？’孙姨张着嘴停了一会儿，把包放到地上，说自己没在发洪水的时候走过那边。"],
          ["Yun moved back to give them space. When she passed the panel later, Fang was showing Sun exactly where she'd been standing when she asked to go home. Sun was looking at the floorboards. ‘Here?’ she said, and slid one foot sideways until Fang told her to stop.", "云往后退，让两人好说话。后来她又从那块展板旁经过，方姨正在指给孙姨看，自己问怎么回家的时候站在什么地方。孙姨低头看着地板。‘这里？’她一边问，一边把一只脚往旁边挪，挪到方姨叫她停。"],
        ],
      },
      {
        title: ["Who Gets Asked", "这个问题该问谁"],
        text: [
          ["Fang stood by the panel for a long time on Saturday. ‘You've taken my sentence off the wall,’ she said when Yun came up. ‘I understand leaving it off. I'd still like to know what happens when someone comes in and tells you it was all voluntary.’ Two visitors were reading so close to them that Yun could see a thread hanging from one's sleeve.", "星期六，方姨在展板前站了很久。云走过去，她说，‘你把我那句话从墙上拿下来了。’她顿了顿，‘不放我也理解。我就是想知道，要是有人走进来，跟你说大家全是自愿的，你会怎么答。’有两位参观者离她们很近，云看得见其中一人袖口垂着一根线。"],
          ["Yun said she would ask them which part they had seen for themselves, and whether they could speak to some of the people who had been there. ‘Then ask me too,’ Fang said. The visitor with the loose thread turned. He had worked in the packing room. He asked if he could stay to hear what they were saying.", "云说，她会先问那人，哪些是亲眼见过的，再问能不能去和几个当时在场的人谈谈。‘那也来问我。’方姨说。袖口挂着线的那位参观者转过来。他从前在包装车间上班，问能不能留下来听她们讲。"],
          ["Fang looked at him and pulled a chair away from the wall. Yun brought another. The printed panel kept the record as they had left it, with the question open. Yun fetched a card she could give Fang if she decided she wanted to add something in writing after they talked.", "方姨看了他一眼，从墙边拉出一把椅子。云又搬来一把。展板照定稿时的样子挂着，那个问题仍悬在那里。云去取了一张空白卡。谈完之后，方姨要是愿意写些什么，就可以用它。"],
        ],
      },
      {
        title: ["A Chair by the Door", "门边的一把椅子"],
        text: [
          ["On Saturday, at the first review meeting, Fang sat by the door with her coat on. Two members of the crew had called to say they couldn't make it. A third sent in a paragraph through his grandson, who waited nervously while Ms. Ren took the paper out of the envelope. There was a date at the top that was a day later than the flood. Nobody in the room was sure what it referred to.", "星期六，第一次核对会上，方姨穿着外套坐在门边。两个当年的工友来电话说，赶不过来。还有一个请孙子捎来一段话。任老师从信封里抽纸时，那个年轻人紧张地等着。纸顶上写了个日期，是洪水后的第二天。在座的人都不确定写的是哪件事。"],
          ["The grandson began to apologise for his grandfather. Fang put her cup down. ‘You can bring him the question,’ she said. ‘We can leave him a chair for next time.’ She took her own coat off and hung it over the back of the chair. When Ms. Ren asked whether anyone could come a second time, Fang said she could do a Monday if she left early enough to collect her grandson.", "年轻人刚开口替爷爷说抱歉，方姨放下了杯子。‘你可以把问题带回去问他。’她说，‘下次给他留把椅子。’她脱下自己的外套，搭到椅背上。任老师问谁还能再来一趟，方姨说星期一可以，只要能早点走去接外孙。"],
          ["As people left, Yun wrote down the questions for the grandson. He read them before folding the paper. On the other side of the door, a visitor who had missed the postponement notice was waiting to be let in. Yun carried a chair out to her and stayed to explain why the room behind them had been open to some people that afternoon.", "人们散开时，云把问题写给那个年轻人。他先读了一遍，才把纸折起来。门外有位参观者没看到延期通知，还在等着进场。云搬了把椅子出去给她，留下来说明，为什么那天下午会有人能进身后的展厅。"],
        ],
      },
    ],
    [
      {
        title: ["Which Side of the Canal?", "运河的哪一边？"],
        text: [
          ["Yun's father came into the exhibition without his walking stick. She could see him making each turn a little wider than he needed to so that he could rest a hand on a table. When he reached the two accounts, he stood there long enough for the visitors behind him to go past. One of them knew him. ‘You were there,’ she said, and waited for him to turn.", "父亲没拄拐杖，走进了展厅。云看见他每次转弯都刻意兜大一点，好在桌上扶一把。走到两份讲述前，他站了很久，后面来参观的人都先过去了。其中有位认识他。‘你当时在场。’她说，等他转过脸。"],
          ["He asked the visitor which side of the canal she had lived on. When she answered, he pointed across the room to a photograph of the mill gate. ‘Going that way made sense if you lived where you did,’ he said. He left his hand on the glass case. ‘I told Fang to wait because I still thought there would be a way over.’", "父亲问她当年住在运河哪一边。听完她的回答，他指向房间另一头那张工厂大门的照片。‘住你原来那个地方，走那边说得通。’他说，手仍搭在玻璃柜上。‘我让方姨等着，是因为那会儿我还觉得能找着地方过河。’"],
          ["The visitor asked when he knew there wouldn't be. Yun watched his thumb move along the edge of the case. ‘A bit later than she did, probably,’ he answered. When Yun brought him his stick from the cloakroom, he took it and stayed where he was. There was another visitor waiting to ask about the road.", "参观者问，他什么时候才知道过不去了。云看见父亲的拇指沿着柜沿慢慢移。‘大概比她晚一些。’他答。云从寄存处拿来拐杖，父亲接过，没挪步。还有一位参观者在等着问他那条路。"],
        ],
      },
      {
        title: ["The Crossing on the Map", "地图上的渡河处"],
        text: [
          ["A girl drew her finger across the canal on the 1998 map next to the case. ‘Why didn't they go over here?’ she asked. Her grandfather had started to answer before he realised where her finger was. He put his glasses on and pulled her gently out of the path of another visitor. Then he pointed to a tiny word beside the crossing. ‘Ferry,’ he said.", "一个女孩用手指在展柜旁一九九八年的地图上划过运河。‘他们为什么不从这里过？’她问。爷爷刚想回答，才留意到她指的地方。他戴上眼镜，轻轻把她从另一个参观者要走的路上拉开，再指着河边一个很小的词。‘渡船。’他说。"],
          ["Yun asked whether the ferry had still been running the night of the flood. The man lowered his glasses and said they would have to ask someone who had lived nearer the landing. His granddaughter asked if he knew who that was. He took so long to answer that she began tracing the canal again, more slowly this time.", "云问洪水那晚渡船还开不开。老人把眼镜往下一挪，说这得问渡口附近的人。孙女问他知不知道该找谁。他很久没有回答，女孩就又沿运河描了一遍，这次手指慢了些。"],
          ["At the desk, Yun recorded a new question about the ferry. The girl wrote the crossing's name beside it, checking each letter on the map. On their way out, the grandfather asked if there was a bench nearby. He wanted to sit for a minute and see whether he could remember the ferry worker's surname.", "云在桌前添了一条关于渡船的问题。女孩把渡口的名字写在旁边，一个字一个字对着地图核。出去时，爷爷问附近有没有长凳。他想坐一会儿，想想能不能记起撑船人姓什么。"],
        ],
      },
      {
        title: ["A Walk with the Neighbours", "和邻居一起走一段"],
        text: [
          ["The first Sunday after the cancelled opening, Yun and her father met four former workers by the new bridge. Two went ahead, arguing about where the old railing had stood. One woman stayed with Yun. She had come by bus the day before and found the mill shut. ‘I was cross all the way home,’ she said, matter-of-factly. Yun asked if she had time for the whole walk today.", "取消开幕后的第一个星期日，云和父亲在新桥边见到了四个老工人。两人抢先走到前面，争起旧桥栏杆原来在什么位置。一位女工留在云身边。前一天她搭公交来过，到了才发现工厂关着门。‘回去一路我都在生气。’她平平常常地说。云问她今天有没有时间走完全程。"],
          ["At the old crossing the woman said the flood had reached the bottom of the mill gate before the shift ended. A second worker remembered the top step still being dry. Yun's father started to settle it and stopped. He asked where they had each been standing. Between the two remembered places lay three doors and a long stretch of wall.", "到旧渡河处，那位女工说，下班前洪水就到了厂门底下。另一位记得最高一级台阶还是干的。父亲刚想判个准，又停下来，问她们各自站在哪儿。两人记得的位置之间，隔着三道门和长长一截墙。"],
          ["That evening Yun wrote down both locations. Her father asked her to leave room below them. The woman who had come on the wrong day had agreed to compare photographs next week, provided Yun helped her get home afterward. Yun added the last bus time to the margin before she put the notebook away.", "那天晚上，云把两个位置都记下来。父亲请她在下面再留点空。白跑过一趟的女工已经答应下个星期来核对照片，只是结束后要请云帮她搭上回家的车。云把末班公交的时间记到页边，这才收起本子。"],
        ],
      },
    ],
    [
      {
        title: ["The Twelve-Second Visitor", "停了十二秒的参观者"],
        text: [
          ["Jun brought his son to the opening. The boy read the first account and dashed to the side wall for the photograph of the towels. Jun had time to turn his head toward the second account before his son called him over. He looked around for Yun. She could see him deciding whether to finish reading while the boy called again. He went to the photograph.", "开幕那天，阿俊带了儿子来。孩子读了第一份讲述，就飞奔到侧墙去看晾毛巾的照片。阿俊刚转头看第二份，儿子已经喊他过去。他四下找了找云。云看出他还在犹豫要不要读完，孩子又叫了一声。他就去了照片那边。"],
          ["A few minutes later the boy came back. ‘Why were they drying towels if the whole town was wet?’ he asked. Jun looked at the wall with him this time. Yun heard him start to answer, then break off at the name Fang. The two of them stood together, moving their eyes along the lines at different speeds.", "过了几分钟，孩子回来了。‘整座镇都湿透了，他们干吗还要晾毛巾？’他问。这一次阿俊和他一起看展板。云听见他刚要回答，看到方姨的名字，又停了。父子俩并排站着，目光沿着字行往下移，一个快些，一个慢些。"],
          ["When they had finished, Jun took his son to look for the room where the towels had been carried. The boy came back around the corner to ask Yun who Fang was. Across the room, Fang was talking to an old friend. Yun pointed her out and suggested that he wait until she had finished talking. He found a place where he could watch the two women without getting in anyone's way.", "读完，阿俊带儿子去找当年搬毛巾的地方。孩子又从拐角探回来，问云谁是方姨。展厅另一边，方姨正在和老朋友说话。云指给他看，请他等方姨把话说完。孩子找了个地方，既能看见那两个人，也不挡别人的路。"],
        ],
      },
      {
        title: ["At the Side Wall", "在侧墙边"],
        text: [
          ["The dates on the new panel were clear enough for a family to read together. At the side wall, however, the photograph still looked like the last line of an old story. A man lifted his daughter so she could see the towels swinging above the water. ‘That's where they stayed to help,’ he told her. ‘All of them.’ He had passed straight from the photograph to a conclusion the new panel had been written to leave open.", "新展板上的日期排得很清楚，一家人可以凑在一起读。侧墙那张照片却还像在替老故事作结。一位父亲举起女儿，让她看水面上方随风飘动的毛巾。‘他们就是在这儿留下来帮忙的。’他告诉她，‘所有人都留下了。’他只看了照片，就得出了一个结论。那个问题在新展板上仍没有定论。"],
          ["Yun went over and asked the man where he had heard that. He shifted his daughter to his other arm. His aunt used to work at the mill and spoke with pride about the towels. The little girl looked at Yun. ‘Is that towel hers?’ she asked. Yun waited while the father set her down. He crouched beside her and said he could ask his aunt which part she remembered.", "云走过去，问他这个说法是从哪里听来的。男人把女儿换到另一边抱。他姑姑从前在厂里做工，说起那些毛巾时很自豪。小女孩看着云。‘有一条是她的吗？’她问。云等爸爸把她放下来。他蹲在女儿身旁，说可以去问姑姑，她记得的是哪一段。"],
          ["At closing, Yun asked Ms. Ren if they could give the photograph a new caption identifying when it was taken and what was in the frame. They put the new card right beside the towels. When Yun backed up to the doorway, she could see the date without walking all the way to the centre of the room.", "闭馆时，云问任老师，能否给照片换一张说明卡，写明拍摄的时间和拍到的东西。两个人把新卡片贴到紧挨着毛巾的位置。云退到门口，还没走进展厅中央，已经能看清日期。"],
        ],
      },
      {
        title: ["The Proofs in the Window", "橱窗里的两张样稿"],
        text: [
          ["Yun went to the print shop on Saturday to collect paper for the new review meeting. Jun had put the postponement notice in his window. A woman on her way to the mill stopped so suddenly that the person behind her nearly walked into her. She came in to ask whether the staff had noticed how much trouble it took to change a shift at short notice.", "星期六，云去印刷店取下一次核对会要用的纸。阿俊把延期通知贴在橱窗里。有个正往厂里去的女人突然停下，后面的人差点撞上她。她走进来问，布展的人知不知道，临时换一班有多麻烦。"],
          ["Yun told her the decision had been hers as well as Ms. Ren's. The woman eyed the two rough proofs on the counter. She had spent a summer packing towels, though she had left before the flood. ‘Let me look while I'm here,’ she said. She read both, asked whether there was room to write a question, and borrowed Jun's pen before he had quite worked out where to put the next order.", "云告诉她，延期是自己和任老师一起决定的。女人看了看柜台上的两张试印稿。她在厂里打过一暑假的毛巾包，洪水前就离开了。‘来都来了，让我看看吧。’她说。她把两张都读了，问有没有地方写个问题。阿俊还没想好下一单要放哪儿，她已经向他借了支笔。"],
          ["The shop was still busy when she left. ‘You can put my question up for the next person,’ she told Yun. Yun copied it onto a card and laid it behind the notice. From the pavement the woman turned and saw it there. She lifted one hand to her forehead, shading her eyes to make sure her question faced the street.", "女人走时，店里还很忙。‘你可以把我的问题贴出来，让下一个来的人看。’她对云说。云把问题抄到一张卡片上，摆在通知后面。女人走到人行道上，回头看见了。她举手遮住额前的光，想看清自己写下的问题是不是朝着街面。"],
        ],
      },
    ],
  ],
} satisfies BookStory;

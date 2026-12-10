import type { BookStory } from '../book-story-types';
import openingExpansion from "./expansions/toefl/1";
import catalogExpansion from "./expansions/toefl/2";
import missionExpansion from "./expansions/toefl/3";
import hearingExpansion from "./expansions/toefl/4";
import custodyExpansion from "./expansions/toefl/5";
import endingExpansion from "./expansions/toefl/6";

export default {
  title: ["Please Leave the Silence In", "请保留这段沉默"],
  expansion: [openingExpansion, catalogExpansion, missionExpansion, hearingExpansion, custodyExpansion, endingExpansion],
  aftermathPosition: "after",
  opening: {
    title: ["The last minute on the reel", "盘带上的最后一分钟"],
    text: [
      [
        "When the woman on the tape stopped talking, I took my headphones off. The meters on the deck kept moving. I put the headphones back on and heard a chair scrape and a sharp little sound that could have been a laugh. Then the woman said, ‘Can you leave that bit in? My sister would know what I meant.’ I moved my finger away from the stop button.",
        "带子里的女人不说话了，我摘下耳机。录音机上的电平表还在跳。我把耳机戴回去，听见椅子擦过地面，还有一声短促的响动，像是笑了一下。然后女人说：‘这段能留着吗？我姐姐一听就知道我什么意思。’我把手指从停止键上移开。",
      ],
      [
        "Outside the listening room, someone was sliding yellow labels over the door handles. Facilities was closing the basement for pipe work as soon as the semester ended. The Night Window collection had been here since the university's radio station still signed off at midnight. As its last graduate assistant, I got paid by the hour to make digital copies and fill in the catalog. I'd learned to leave the light off at the back of the room. Otherwise I could see how many boxes there were.",
        "试听室外面，有人正把黄色标签套到门把手上。学期一结束，后勤部门就要封闭地下室，开始修管道。夜窗档案最早搬到这里时，大学电台还会在午夜结束播音。我是它最后一名研究生助理，按小时领薪，做数字副本，填档案目录。我已经习惯不开房间后面的灯。开了灯，就能看清那儿还有多少箱子。",
      ],
      [
        "A folded note dropped out when I lifted the reel case. Someone had written PLEASE LEAVE THE SILENCE IN, hard enough to score the cardboard. Mel Vidal, the archivist, came in carrying a box of printer paper. She put it down with the care of someone setting groceries on a sleeping person's lap. ‘Hearing's at four,’ she said. ‘Have you got something they should hear?’",
        "我一抬盘带盒，一张折好的纸条掉了出来。有人写着‘请保留这段沉默’，用力到在纸板上留下了划痕。档案员梅尔·维达尔抱着一箱打印纸进来。她轻轻把箱子放下，像是把刚买的东西搁到一个睡着的人腿上。‘四点听证。’她说，‘你手上有没有什么该让他们听一听的？’",
      ],
    ],
  },
  openingChoice: {
    label: ["Play Mel the last minute", "把最后一分钟放给梅尔听"],
    consequence: ["Mel stays beside the machine until the tape reaches its end.", "梅尔留在机器旁，直到带子走完。"],
  },
  briefing: {
    title: ["Who is allowed to press play?", "谁可以按下播放键？"],
    text: [
      [
        "At three, I found Mel and Noah Ramirez in the faculty lounge sharing an orange over the relocation plan. Noah ran the local history room at the West Steps public library. He'd brought a measuring tape and a list of what his shelves could hold. When the dean's aide asked if the university could put the collection online, he handed her an orange segment and asked what she meant by ‘the collection.’",
        "三点，我在教职工休息室找到梅尔和诺亚·拉米雷斯。两人正分一个橙子，底下摊着搬迁方案。诺亚负责西阶公共图书馆的地方历史室，带了卷尺，也列了张清单，算过书架能放多少东西。院长助理问大学能不能把档案放上网，他递给她一瓣橙子，问她说的‘档案’具体指哪些。",
      ],
      [
        "Night Window had started as a broadcast from an empty classroom. Over the years the volunteers had saved broadcasts, interviews that had never aired, and a set of recordings of ordinary sounds around the neighborhood. Permission to record was often written on the box. Permission to broadcast or share later was sometimes on a separate sheet. Sometimes it was on the tape itself. Mel pointed out four boxes with active questions about the catalog or the terms of deposit.",
        "夜窗从一间空教室里的广播开始。多年来，志愿者留下了播出节目、从未播出的访谈，还有一组在周边街区录下的日常声音。许可录音的话常写在盒子上，至于能不能播出、以后还能不能分享，有时另有一张纸，有时就录在带子里。梅尔指给我看四个箱子，每个都有尚未解决的问题，涉及目录内容或当初寄存的条款。",
      ],
      [
        "I had an hour. She would supervise if I played anything with a restriction. I put my student ID down on the desk and shifted it twice before I found a spot without crumbs. We were supposed to decide what happened to these records once the basement closed. I wanted to finish one small argument while we still had the machine to hand.",
        "我还有一小时。要播放有使用限制的内容，梅尔会在场监督。我把学生证搁在桌上，连挪了两次才找到没沾橙子屑的地方。我们得决定地下室关闭后这批材料怎么办。趁机器还在手边，我想先把一桩小小的争议弄明白。",
      ],
    ],
  },
  missions: [
    {
      choice: {
        label: ["Read the kitchen interview against its transcript", "对照文字稿听食堂访谈"],
        consequence: ["You'll follow one disputed word through the tape, the draft and the index.", "你将顺着一个有争议的字眼，对照录音、文字稿和索引。"],
      },
      chapter: {
        title: ["Who stayed behind", "谁留了下来"],
        text: [
          [
            "Teresa Moreno came to the listening room with her hair still flattened on one side from a nap. Her daughter Camila had emailed us about a transcript of an interview Teresa gave during a campus kitchen strike. Halfway down page four the English reads, ‘They stayed in the dining hall until dawn.’ Teresa took a pencil out of her coat and tapped the word ‘they’ four times.",
            "特蕾莎·莫雷诺来到试听室，午睡压扁的一边头发还没理好。她女儿卡米拉发过邮件，说的是特蕾莎在一次校园食堂罢工期间接受采访的文字稿。英文版第四页中间写着：‘他们在食堂待到天亮。’特蕾莎从外套里掏出铅笔，在‘他们’上敲了四下。",
          ],
          [
            "On the tape, Teresa switches into Spanish midway through the story. Just as she says who stayed, someone pulls a stack of dishes across the table. We can hear the end of the verb and the long breath after it. The translator had picked a plausible reading from an earlier version of the story. From that, the cataloger had inferred Teresa had left before the overnight sit-in.",
            "录音里，特蕾莎讲到一半换成了西班牙语。她刚说到谁留了下来，就有人拖着一摞盘子擦过桌面。我们能听见动词的词尾，以及紧接着的一口长气。译者根据这个故事的早期版本，选了一种说得通的解读。编目员由此推断，特蕾莎在彻夜静坐开始前已经离开了。",
          ],
          [
            "‘I stayed,’ Teresa said. She put her fingertip on the paper as though she could feel the dishes move. ‘I don't know what I said into the microphone.’ Camila had brought a phone to make a new recording if her mother wanted. There was also time to look up the translator's working notes. Teresa set the pencil between those two things and waited for me to offer her a chair.",
            "‘我留下了。’特蕾莎说。她指尖按着纸，仿佛还能感觉到盘子在动。‘至于对着话筒我说了什么，我不知道。’卡米拉带了手机，如果母亲愿意，可以再录一段。我们也还来得及去翻译者当年的工作笔记。特蕾莎把铅笔放在手机和笔记之间，等我想起来请她坐下。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Record Teresa's recollection with her permission", "征得特蕾莎同意，录下她现在的回忆"],
            consequence: ["Teresa can add a dated statement to the interview record and choose who may hear it.", "特蕾莎可以补录一段标明日期的陈述，并决定谁可以听。"],
          },
          hearing: [
            [
              "Teresa asked to read her new statement aloud. She remembered staying until a baker came in to light the ovens. Then she said, ‘My sister used to say it was the dishwasher. You can write that, too.’ I stopped typing and asked whether she wanted the whole remark to go in. She took her glasses off to think about it.",
              "特蕾莎提出自己读那段新陈述。她记得一直留到面包师来开烤炉。接着她说：‘我姐姐以前说来的是洗碗工。你也可以写进去。’我停下打字，问她要不要把整句话收进去。她摘下眼镜，想了一会儿。",
            ],
            [
              "The committee waited while she decided. She allowed the note to be read by future listeners who had permission to hear the original interview. There was a line on the form about publication. She drew a neat stroke through it, signed below, and asked me for a photocopy.",
              "委员会等着她拿主意。她同意把补充说明交给将来获准听原访谈的人阅读。表格里有一行涉及公开发表。她利落地用一笔划掉，在下面签字，又问我要了一份复印件。",
            ],
          ],
          proceed: {
            label: ["File the dated statement with the interview", "把注明日期的陈述与访谈一同归档"],
            consequence: ["Teresa's new recollection stays attached to the original with her chosen access restriction.", "特蕾莎的回忆与原访谈一起保存，按她指定的范围开放。"],
          },
          decisionLead: [
            "Teresa folded her copy of the form with the crossed-out line on the outside. I asked whether Camila could see the statement if they came in together. ‘Ask me when we come in,’ she said. I took Camila's name out of the draft list of approved listeners and left space for Teresa to add it herself.",
            "特蕾莎把表格副本折起来，被划掉的那一行露在外面。我问，两人要是一起来，能不能给卡米拉看那份陈述。‘等我们来了再问我。’她说。我把卡米拉的名字从拟定的试听名单里删掉，留了地方让特蕾莎自己添。",
          ],
          resolution: {
            index: 1,
            choice: {
              label: ["Fund supervised listening by appointment", "为预约制的受监督试听拨款"],
              consequence: ["Teresa can come back with Camila and decide what they may consult together.", "特蕾莎可以和卡米拉再来，由她决定两人能一起查阅哪些材料。"],
            },
          },
          aftermath: [
            "Teresa called about the word ‘dawn’ on her copy. The dining hall had no windows on the side where they sat. ‘Put the baker in,’ she said. ‘That’s how I knew.’ We added her clarification to the dated statement and sent it back for her approval.",
            "特蕾莎看到副本里的‘天亮’，打来了电话。她们坐的那一侧没有窗户。‘把面包师写进去。’她说，‘我是靠这个知道的。’我们把她的补充写进那份标了日期的陈述，再请她确认。",
          ],
          outcomes: [
            [
              ["Teresa brought her daughter to hear the cleared recording from the dining hall. The gallery guide asked if she remembered the exact hour the baker came in. Teresa told him what she remembered, then asked him to leave her recollection off his tour.", "特蕾莎带女儿来听那段已获授权的食堂录音。讲解员问她还记不记得面包师进来的确切时间。特蕾莎把自己记得的事告诉了他，又请他别把这段回忆加进讲解。"],
              ["He gave her a copy of the printed tour sheet to check. She circled a question that asked visitors to guess the hour from the sounds in the room. The following weekend he asked them to listen for the order in which people arrived.", "他把印好的讲解单给她看。她圈出一道请参观者凭屋里的声音猜时间的问题。到了下个周末，他改请大家听听人们到场的先后顺序。"],
            ],
            [
              ["At a later visit Teresa asked the attendant to bring in the dated statement after she and her daughter had listened. Her daughter had written a time beside the wrong speaker. Teresa read her clarification and waited while her daughter drew an arrow to the other line.", "后来再来试听时，特蕾莎请值班员等她和女儿听完，再把注明日期的陈述拿来。女儿把一个时间记在了另一位说话人旁边。特蕾莎念了补充说明，等女儿画个箭头，把时间指回另一行。"],
              ["They used the last few minutes to list things they wanted to ask the baker's family. Teresa took the list home in her coat pocket. She asked her daughter to come round on Sunday so they could make the first call together.", "她们用最后几分钟列出想问面包师家人的事。特蕾莎把单子放进大衣口袋带回家，叫女儿星期天过来，两人好一起打第一个电话。"],
            ],
            [
              ["When Teresa checked the new library entry, she asked to see what a visitor would get by following the link to her dated statement. The public screen showed its title and the access note. She asked Noah to add the date so readers would know how long after the interview she had made it.", "特蕾莎核对图书馆的新目录时，请诺亚演示一下，参观者顺着链接能看到她那份注明日期的陈述的哪些内容。公开页面上有标题和查阅说明。她请诺亚把日期也加上，好让人知道那是采访过了多久才补写的。"],
              ["Noah printed the entry for her. She took it to the dining hall and pinned it to the staff noticeboard, with a note saying she would walk to the library with anyone who wanted to find the collection.", "诺亚把目录条目打印给她。她带去食堂，钉在员工布告栏上，附了张纸条，说谁想找这批档案，她可以陪着去图书馆。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Trace the translator's decision", "查清译者为何这样落笔"],
            consequence: ["The catalog will reflect where the recording leaves the translation uncertain.", "目录会明确说明，录音的哪一处让译法无法确定。"],
          },
          hearing: [
            [
              "I took two versions of page four to the hearing. In the pencil draft the translator had put brackets around ‘they.’ On the typescript the brackets were gone. The paragraph had already used ‘they’ twice before the disputed line. I laid a ruler under the last one so everyone could see how easily it followed the first two.",
              "我把第四页的两个版本带到听证会上。铅笔草稿里，译者给‘他们’加了方括号，打字稿里括号消失了。争议那一句之前，这段已经用了两次‘他们’。我拿尺子垫在最后一处下方，让大家看第三个‘他们’是多么顺理成章地跟着前两个滑了下来。",
            ],
            [
              "‘Do I get a bracket around me now?’ Teresa asked. I showed her the proposed note. It would stay alongside the transcript, with the words obscured by the dishes marked explicitly. The catalog would drop the claim that she had left. She read the note, then ran the edge of her thumb over the crease in the original page.",
              "‘现在轮到给我加个括号了？’特蕾莎问。我把拟好的注释递给她。注释会留在文字稿旁，清楚标明哪几个字被盘子声盖住了。目录会删掉她当时离开了的说法。她读完，又用拇指边缘抚过原稿上的折痕。",
            ],
          ],
          proceed: {
            label: ["Annotate both versions of the transcript", "在两版文字稿旁加注"],
            consequence: ["The visible annotation marks the uncertain word and corrects the catalog's inference.", "读者能看到哪一个字眼尚未确定，以及目录原先的推断已经更正。"],
          },
          decisionLead: [
            "I put the correction into the catalog draft and tried opening it the way a visitor would. The search still returned the sentence about Teresa leaving. She leaned over my shoulder and pointed to it with her pencil. I took the sentence out of the search summary while she watched, then showed her the note that would stay with page four.",
            "我把更正补进目录草稿，再用访客的方式打开页面。搜索结果里仍有那句说特蕾莎离开了的话。她俯身从我肩头看过来，用铅笔指给我看。我当着她的面删掉搜索摘要里的那句话，又把将来会随第四页保留的注释给她看。",
          ],
          aftermath: [
            "Teresa let the department that had ordered the translation see our correction. An instructor asked whether she would approve a clean copy of page four for class. She ran a finger down the annotation. ‘They ought to read this part, too,’ she said. On the permission form she initialed just the lines we had discussed.",
            "特蕾莎让当初委托翻译的院系看了我们的更正。一位老师问，能不能准许课堂上用一份不带标记的第四页。她用手指沿着注释滑下去。‘这段也应该让他们读。’她说。授权表上，她只在刚刚谈到的那几行旁边签了姓名首字母。",
          ],
          outcomes: [
            [
              ["A designer asked Teresa whether the lines she had approved for class could go on a card beside the exhibit. Teresa read the mock-up and found that the annotation would be printed on the reverse. She told him the classroom permission was for a different use and took the draft home to consider.", "一位设计师问特蕾莎，她同意在课堂上用的那几行，能不能做成卡片放在展品旁。特蕾莎看了样稿，发现注释会印在背面。她告诉他，课堂使用是另一种用途，然后把样稿拿回家考虑。"],
              ["She came back with a different proposal. The designer made a card about how the archive handled uncertain translations, without quoting the interview. Teresa brought her daughter in to see where he had put it.", "她回来时提了另一个办法。设计师做了一张卡片，说明档案馆怎样处理存疑的译文，没有引用访谈。特蕾莎带女儿来看那张卡放在了哪里。"],
            ],
            [
              ["At the university desk, Teresa asked the attendant to put both transcripts in front of her and her daughter during their appointment. Her daughter ran her finger to the end of the translated line and found she had been relying on a word the translator had supplied.", "在大学的服务台，特蕾莎请值班员在预约试听时把两版文字稿都拿给她和女儿看。女儿用手指顺着译文摸到那一行末尾，发现自己一直是凭译者补上的一个词来理解那句话的。"],
              ["She was due to give a talk to her reading group that evening. Teresa watched her take the quotation out of her notes, then helped her practice explaining the question in her own words.", "女儿那晚要在读书会上发言。特蕾莎看着她从讲稿里删掉那句引文，又陪她练习怎样用自己的话把疑问讲清楚。"],
            ],
            [
              ["After the transfer workshop, Teresa found that the library's large-print handout had room for only one version of the line she had agreed to share. She asked Noah to run it onto a second page so people could keep the two versions side by side.", "移交后的工作坊结束后，特蕾莎发现图书馆的大字讲义只放得下她同意分享的那一句的一个版本。她请诺亚接着印到第二页，让大家可以把两种说法摊开对照。"],
              ["The extra sheet made the handouts too wide for their old holders. Teresa helped Noah set out a low table by the map, then wrote a short invitation for readers who wanted to bring their own translation questions.", "多了一页，讲义摊开后就放不进原来的架子了。特蕾莎帮诺亚在地图边摆了一张矮桌，又写了几句话，请有翻译疑问的读者也带来一起谈。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Compare the call-in show's two recordings", "比对热线节目留下的两份录音"],
        consequence: ["You'll hear what changed between a live call and a broadcast excerpt.", "你将听出从直播来电到播出选段，中间改了什么。"],
      },
      chapter: {
        title: ["The breath before ‘closed’", "说‘关了’之前那口气"],
        text: [
          [
            "Eli found me by the stairs with a reusable bag full of cables and a note that said I'd asked for the producer. She had been nineteen when she edited Night Window's call-in show. She still set an imaginary pair of faders before sitting down. ‘If your machine has a counter,’ she said, ‘write down the number before you touch anything.’",
            "伊莱在楼梯边找到我，手里拎着一袋线材，还有一张便条，说有个人在找当年的制作人。她十九岁时为夜窗的热线节目剪辑。坐下前，她的手还是习惯性地先调了一对并不存在的推子。‘你的机器要是有计数器，’她说，‘动任何东西之前把数字记下来。’",
          ],
          [
            "The labeled excerpt was short enough to play three times in the time it took the full recording to reach the same sentence. In the short version a caller said, ‘They've closed the clinic.’ In the full version I heard, ‘I thought they'd closed the clinic. That's what the woman at the stop told me.’ The station had filed the short piece under the date the clinic supposedly closed. It had continued taking patients that week.",
            "标好标签的选段很短，完整版走到同一句话的工夫，够放三遍。短版里来电者说：‘他们把诊所关了。’完整版里我听见的是：‘我以为他们把诊所关了。车站那位女士是这么告诉我的。’电台给短版登记的日期，被当成了诊所关门的日子。那一周诊所其实还在接诊。",
          ],
          [
            "Eli leaned closer on the second play. The voice she'd made sound certain was still alive. The caller had asked to stay anonymous on the air. The full recording went on to include a few details we couldn't safely share. Once Eli took off the headphones she rubbed at the skin behind one ear and asked how many people had heard our copy.",
            "第二次播放时，伊莱凑近了一些。被她剪得像是十分确定的那位来电者还活着。当年对方要求播出时匿名。完整版往后还有几处细节，不适合随意公开。伊莱摘下耳机，揉着一只耳朵后面的皮肤，问有多少人听过我们这份录音。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Mark the change in meaning on the edit log", "在剪辑记录里标出语义变化"],
            consequence: ["The chair can verify the change from time references under controlled access.", "主持人可以在受控条件下按时间点核实剪辑带来的变化。"],
          },
          hearing: [
            [
              "In a private session of the hearing, Mel muted the identifying portion before we played the two relevant sentences. I passed around a worksheet marking the times. One committee member started lining up the printouts by the word ‘clinic,’ and then moved the short one a little to the right, to leave a physical gap for the missing words.",
              "在听证会的闭门环节，梅尔先将能暴露身份的部分静音，我们才播放相关的两句话。我传了一张标好时间点的对照表。一位委员先按‘诊所’二字对齐两份打印稿，随后把短版往右移了一点，给少掉的字实际留了一条空隙。",
            ],
            [
              "Eli said the copied excerpt was an artifact of the production process. The chair asked what a listener would see in the catalog. We crossed out the supposed closure date and drafted a description of a caller recounting a rumor. The identifying passage stayed in a restricted master.",
              "伊莱说，这个选段是当年节目制作过程留下的材料。主持人问，听众会在目录里看到什么。我们划掉那条所谓的关门日期，把内容简介改成‘一位来电者转述传闻’。能辨认出身份的那段继续留在限制访问的母版里。",
            ],
          ],
          proceed: {
            label: ["Link the excerpt to the restricted edit log", "将选段与受限的剪辑记录关联"],
            consequence: ["The public description identifies the rumor while authorized reviewers can verify the cut.", "公开说明点明这是传闻，获准查阅的人可以核实那道剪口。"],
          },
          decisionLead: [
            "A committee member held up the worksheet and asked if she could take it to class. Mel put a clean copy of the public description beside it. The time references would tell a reader where to look for the caller's details in the master, so I collected the worksheets before the attendee folders were packed. The committee member took the clean page instead.",
            "一位委员举起对照表，问能不能带去上课。梅尔在旁边放了一份干净的公开说明。表里的时间点能让人顺着母版找到来电者的身份线索，所以我趁与会者还没收好文件夹，把对照表一张张收了回来。那位委员拿走了公开说明。",
          ],
          aftermath: [
            "When we copied the short recording for preservation, I gave the edit log its own reference number. Eli pulled the slip toward her and read the number back to me digit by digit. On the first try she'd got two of the digits in the wrong order.",
            "为保存短版而备份时，我给剪辑记录单独编了号。伊莱把纸条拉到自己面前，一个数一个数地念给我核对。第一遍，她把两个数字的顺序念反了。",
          ],
          outcomes: [
            [
              ["A retired station technician came to the exhibit and offered Eli a copy of the disputed excerpt from his own collection. She asked him to hold it while we checked the rights. The reference number on the restricted edit log gave our archivist enough to identify the version without taking the copy.", "一位退休的电台技术员来参观，说可以把自己收藏的争议片段复制一份给伊莱。她请他先留着，等档案馆查清授权。受限剪辑记录上的编号已经足够让档案员辨认出版本，无须把那份录音收进来。"],
              ["Eli went back to the technician with a blank inventory sheet. He spent an afternoon with her listing the tapes he held and marking the programmes for which he still had paperwork.", "伊莱拿着一张空白清单又去找那位技术员。两个人花了一下午列出他手头的磁带，并标明哪些节目还留着手续材料。"],
            ],
            [
              ["The listening room attendant saw the link to the edit log when she prepared a packet of cleared calls. She brought the inventory to Eli to check which note could go in the packet. Eli showed her the public description that went with the reference number.", "试听室值班员整理获准查阅的来电材料时，看到了通向剪辑记录的链接。她拿着目录来找伊莱，核对哪份说明能放进材料包。伊莱把该编号对应的公开说明指给她看。"],
              ["At the next staff training, Eli sat at the desk and let a new attendant take her through the same request. He found the public note without opening the log. She stayed until he could do it with a second request on the counter.", "下次员工培训时，伊莱坐在服务台前，让新值班员按同样的申请走一遍流程。他没打开剪辑记录就找到了公开说明。她又等他接过柜台上的第二份申请，确认他也能处理。"],
            ],
            [
              ["Once the cleared broadcasts reached the library, one printed inventory still gave the old station number for the disputed cut. Eli helped Noah follow that number to the university's restricted log and check which public description the two catalogs could share.", "获准移交的广播录音到了图书馆之后，一份纸质目录里，有争议的剪辑还用着电台原来的编号。伊莱帮诺亚顺着那个编号找到大学的受限剪辑记录，核对两边的目录可以共用哪份公开说明。"],
              ["Noah replaced the inventory sheet in the library's reference binder. Eli took the old sheet back to the station so the next person cleaning out a desk would have the new reference alongside the old one.", "诺亚换了图书馆查阅夹里的目录页。伊莱把旧页带回电台，把新旧编号放在一起，免得下一个清理办公桌的人找不到对应条目。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Ask Eli for an attributed correction", "请伊莱署名说明剪辑失误"],
            consequence: ["A producer's statement can travel with the excerpt while protecting the caller's identity.", "制作人的说明会随选段保留，同时保护来电者的身份。"],
          },
          hearing: [
            [
              "Eli began by explaining what a broadcast slot used to cost. Then she stopped, crossed out her first sentence, and started again. ‘I took out the words that told you where the information came from.’ She watched the chair write it down. ‘You can put my name next to that.’",
              "伊莱起先解释当年的一个播出时段有多金贵。说到一半，她停下来划掉第一句，重新开始。‘我剪掉了说明消息来源的那些话。’她看着主持人记下这句。‘旁边可以写我的名字。’",
            ],
            [
              "Someone asked whether the caller should endorse the correction. Her name was absent from the release, and the station's promise of anonymity was clear. Eli let a length of cable unwind in her lap before she answered. ‘I've got my own name here,’ she said. ‘Read me back the line with my name in it.’",
              "有人问要不要请来电者也认可这份说明。授权书上没有对方的名字，电台当初承诺匿名倒是写得清清楚楚。伊莱任一截线材在膝上散开，过了一会儿才回答。‘我自己的名字在这儿。’她说，‘请把写了我名字的那行再念一遍。’",
            ],
          ],
          proceed: {
            label: ["Attach the producer's signed correction", "附上制作人签名的说明"],
            consequence: ["Eli takes responsibility for the edit in a statement that can be shared under her name.", "伊莱在可以署名公开的说明里为那次剪辑负责。"],
          },
          decisionLead: [
            "I set a draft exhibit caption beside Eli's signed page. She gave me permission to quote the line with her name on it, then checked that the space for the audio file was still blank. Mel clipped a copy of the broadcast release to the draft so the curator could see exactly which use it covered.",
            "我把展签草稿放到伊莱签过字的那一页旁边。她同意我引用署了名的那句话，又确认音频文件那一栏还空着。梅尔把当年播出许可的复印件夹到草稿上，让策展人看清那份许可究竟涵盖哪一种用途。",
          ],
          resolution: {
            index: 0,
            choice: {
              label: ["Exhibit cleared audio and explain Eli's edit in writing", "展出已获授权的录音，用文字说明伊莱的剪辑"],
              consequence: ["The exhibit can quote Eli's signed correction while the disputed call stays in storage.", "展览可以引用伊莱签过字的说明，有争议的来电录音继续留在库房。"],
            },
          },
          aftermath: [
            "Eli came by with headphones she'd bought for a granddaughter. She tried them while I read her correction from the screen. She heard herself say ‘I took out’ and asked us to keep that verb when we made a shorter description for the catalog.",
            "伊莱带着给孙女买的耳机过来。我照着屏幕读那份说明时，她正好试戴。听到自己那句‘我剪掉了’，她请我们给目录写简版说明时，保留那个动词。",
          ],
          outcomes: [
            [
              ["A listener recognised Eli's name below the explanation in the gallery and asked if she would speak to his radio class. Eli agreed to bring her signed correction. She checked with the teacher ahead of time that the class would be working from her words and the cleared example.", "一位听众认出了展厅说明下面伊莱的名字，问她愿不愿到他的广播课上讲讲。伊莱答应带上署名说明，事先跟老师确认，课堂上用的是她写的那段话和已经获准播放的例子。"],
              ["The students each brought in a sentence they had cut down for time. Eli stayed after the bell with a student whose revised sentence now seemed to come from somebody else. The two of them went back through his notebook to find where he had lost the attribution.", "每个学生都带来一句为了节省播出时间而删短过的话。下课铃响后，伊莱留下来陪一位学生。他改完的那句话听起来像是另一个人说的。两人翻回他的笔记，找出是在哪一步删掉了出处。"],
            ],
            [
              ["The law student sent Eli a draft passage about the edit after reading the signed correction. It said the change had been made in the production room. Eli asked for another look at the paragraph and wrote her own name in the margin beside that sentence.", "法学院学生读过署名说明后，把自己写的有关那次剪辑的一段草稿发给伊莱。草稿写的是，改动是在制作间做的。伊莱请她再看一遍那段，在这句话旁边写下了自己的名字。"],
              ["The student came back with the revised paragraph and a question about who checked the script before broadcast. Eli took a later bus that evening so they could sit down with a blank running order and go through it together.", "学生带着改过的一段回来，又问播出前由谁核对稿件。那天晚上伊莱改坐晚一班公交，好跟她坐下来，对着一张空白节目单从头讲一遍。"],
            ],
            [
              ["A librarian making a guide to the transferred broadcasts asked whether she could include Eli's signed correction by name. Eli read the page and approved the quotation. She also asked the librarian to date it, because the guide put the original airdate in large type at the top.", "一位图书馆员在给移交的广播编指南，问能否署上伊莱的名字引用那份说明。伊莱看过那一页，同意引用，又请她注明说明的日期，因为页首已经用大字印了原播出日期。"],
              ["Eli brought an annotated copy to the next volunteer orientation. She put it where people could reach it from the listening desk, then showed Noah how to get in touch if a question came up on a shift she couldn't attend.", "下一次志愿者培训时，伊莱带来了一份做过批注的指南。她把它放到试听服务台伸手够得到的地方，又告诉诺亚，自己不能到场的班次要是有人问起，该怎样联系她。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Identify a bell in the field recordings", "辨认实地录音里的钟声"],
        consequence: ["You'll see whether the tape can corroborate the place marked in the catalog.", "你将查明录音能否佐证目录所标的地点。"],
      },
      chapter: {
        title: ["Eleven seconds after the bell", "钟响后的十一秒"],
        text: [
          [
            "A facilities engineer had requested a recording described in our catalog as ‘Foundry horn, East Viaduct.’ He was preparing a tour of the old industrial sites. I looked out the window at the viaduct through a gap between two buildings and played the file. The sound rose, wavered once and died. Eleven seconds later, a close bell sounded three times. Across the top of the job ticket he'd written, ‘Would love to return this sound to where it belongs.’",
            "一位后勤工程师来借一段录音，档案目录标的是‘东高架桥，铸造厂汽笛’。他在筹备一条老工业遗址的导览路线。我从两座楼之间的缝隙望向高架桥，点开录音。声音升起来，抖了一下，又消失了。十一秒后，近处的钟敲了三下。他在申请单最上方写着：‘很想把这声音带回原来的地方。’",
          ],
          [
            "Nia, who had volunteered with the student crew, came over from the chemistry stockroom to see the label. It was in her handwriting. ‘We reused those cases,’ she said. ‘I didn't always get out the marker.’ In the field notebook she'd logged wind direction, street names and which microphone they borrowed. On the day of this reel, she'd recorded a streetcar from the depot steps and a train from the viaduct.",
            "当年在学生制作组做志愿者的妮娅从化学系库房赶来，想看一眼盒上的字。那是她的笔迹。‘盒子是反复用的。’她说，‘旧字有时懒得拿笔改。’实地笔记记着风向、街名和借了哪支话筒。用到这盘带子的那一天，她在车库台阶上录过有轨电车，也在高架桥录过火车。",
          ],
          [
            "The sharp bell might make the difference. If it was the signal for a streetcar departure, I could check it against a clearly identified recording from the same month. If we could trace Nia's movements that day, we might at least establish which side of the rail yard she'd been standing on. I asked her what she remembered. She held up her hands, palms facing each other, as if there were still a microphone between them.",
            "那几声清脆的钟响也许能帮上忙。假如那是电车发车信号，我可以找同月一段地点明确的录音对照。要是能还原妮娅当天的行程，至少或许能判断她站在铁路站场的哪一边。我问她还记得什么。她双手抬起，掌心相对，仿佛两手之间还夹着一支话筒。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Compare the bell with a documented recording", "拿钟声和来源明确的录音比对"],
            consequence: ["A reliable reference can support an interpretation without settling the whole recording.", "来源可靠的参照能支持一种解读，整段录音的来源仍有待核实。"],
          },
          hearing: [
            [
              "In the documented recording, the bell rang in the same pattern. It also sat against the steady rattle of the depot's rolling door. The rattle was absent on the disputed tape. I played both at the same volume and let the room listen through the silence after each. The intervals supported a streetcar interpretation. The record of where the microphone had been set down was still missing.",
              "在来源明确的录音里，钟也是这么响的，还伴着电车库卷帘门持续的咔嗒声。有争议的那盘带里没录到这阵咔嗒声。我用同样的音量各放一遍，让在场的人一直听完两段钟声过后的沉默。钟响的间隔支持电车信号的推测，但话筒究竟架在哪里，仍没有记录。",
            ],
            [
              "The engineer reached for his coat. Then he put it back on the chair and asked whether the tour could use both bells. Nia asked him where the listeners would be standing. He pulled a folded street map out of his pocket, and the chair gave the two of them the empty end of the table.",
              "工程师伸手去拿外套，随即又把它放回椅背上，问导览能不能用两段钟声。妮娅问他，到时候听众站在哪里。他从口袋里掏出一张折好的街区地图。主持人把桌子空着的那一端让给了他们俩。",
            ],
          ],
          proceed: {
            label: ["Catalog the comparison as supporting evidence", "把声音比对列为佐证"],
            consequence: ["The entry links to the reference and records a qualified interpretation of the bell.", "目录条目关联参照录音，并记下对钟声来源的暂定解读。"],
          },
          decisionLead: [
            "The engineer laid the two file numbers over the first stop on his tour map. Nia moved them to the margin and wrote ‘compare’ between them. He copied that word onto the guide sheet, then asked me to hold the sound files until he'd checked what the tour could play. I put his sheet with the papers for the exhibit.",
            "工程师把两个文件编号摆在导览地图的第一站上。妮娅把它们挪到页边，在中间写了‘对照’。他把这个词抄到导览单上，请我先留着录音，等他查清导览可以播放哪些内容。我把他的导览单放进展览那摞文件里。",
          ],
          aftermath: [
            "The engineer wrote to ask what equipment I had used to compare the sounds. I sent him a photograph of the two file names on an ordinary laptop. Nia asked me to send along the recording levels and the relevant time references so someone else could repeat the comparison.",
            "工程师写信问我用什么设备比对声音。我发给他一张照片：一台普通笔记本电脑，屏幕上是两个文件名。妮娅请我把播放电平和相关的时间点也附上，好让别人能照着再比一遍。",
          ],
          outcomes: [
            [
              ["A visitor heard the cleared excerpt twice and asked Nia how she knew which bell to compare it with. She brought the reference recording and its date to the gallery the following Saturday. He could hear a feature they shared, but the reference had an extra strike the exhibit recording seemed to lack.", "有位参观者把获准播放的选段听了两遍，问妮娅怎么知道该找哪段钟声来比。下个星期六，她带着参考录音和它的录制日期来到展厅。那人听出两段有相似之处，可参考录音里好像多敲了一下。"],
              ["He asked if he could bring his hearing group to try the comparison. Nia checked that both excerpts could be played for the group, then printed the time marks in large type so everyone could follow them together.", "他问能不能带听力互助小组来试着比一比。妮娅确认两段选段都可以放给小组听，就把时间点印成大字，好让大家跟得上。"],
            ],
            [
              ["Nia used another supervised appointment to compare the bell's decay on the two cleared recordings. The quieter part changed when she took off the room's headphones and tried a second pair. She asked the attendant to add the headphone model to her listening notes.", "妮娅又约了一次受监督的试听，比较两段已获授权的录音里钟声怎样渐渐减弱。摘下试听室那副耳机换了一副后，较轻的那段听起来变了。她请值班员把耳机型号记进试听笔记。"],
              ["The attendant helped her find a pair the engineer could use at his workshop. Nia took him the comparison notes and left a blank column where he could record what he heard before she told him about her own trial.", "值班员帮她找了一副工程师在工作间也能用的耳机。妮娅把对照笔记送过去，留出一栏空白，请他先写下听见的声音，再告诉他自己试过的结果。"],
            ],
            [
              ["After the transfer, a reader at the library asked to compare the field recording against the documented bell. The reference came from a different collection. Nia helped Noah check where it was available and add directions to the catalog for anyone who wanted to hear both.", "移交后，图书馆有位读者想把实地录音和来源明确的钟声作个对照。参考录音来自另一批馆藏。妮娅帮诺亚查清在哪里能听到它，又在目录里加了说明，方便想把两份都听一遍的人。"],
              ["The reader brought back notes from his visit to the other collection. Nia spent her lunch break with him checking which time marks he had used, before asking if she could file his comparison with hers.", "读者从那边听完回来，带了笔记。妮娅用午休时间跟他核对用的是哪些时间点，再问能否把他的对照笔记和她的归在一起。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Reconstruct the crew's route from the field notes", "根据实地笔记还原录音小组的路线"],
            consequence: ["The catalog will show what is known about the crew's movements and where the evidence runs out.", "目录将说明能确认小组走过哪儿，以及证据到了哪里就断了。"],
          },
          hearing: [
            [
              "I spread out the field notebook and a city map from the year of the recording. Nia put her finger against a note reading ‘under steps.’ She'd been thinking of the viaduct stairs. On the old map, the original entrance to the streetcar depot had steps, too. We had a separate entry for the equipment pickup with a time but only a cramped dash where the address should have been.",
              "我铺开实地笔记和录音当年的城市地图。妮娅用手指按着一行‘台阶下面’。她原以为说的是高架桥的楼梯。可老地图上，电车库原来的入口也有台阶。器材领取另有一条记录，写了时间，本来该写地址的地方挤着一道短横。",
            ],
            [
              "‘I remember getting wet,’ she told the chair. The chair glanced down at the weather column. It had rained all afternoon. We left two possible locations in the record. Nia asked to have a copy of the map before we packed it away. ‘My walk home went right past both.’",
              "‘我记得身上湿了。’她对主持人说。主持人低头看了看天气栏。那天下了一整个下午的雨。档案里保留了两个可能的地点。我们收起地图前，妮娅要了一份副本。‘我回家正好两处都要经过。’",
            ],
          ],
          proceed: {
            label: ["Keep both locations in the record", "将两个可能的地点同时保留在记录中"],
            consequence: ["Neither candidate location is displayed as confirmed.", "目录将两个地点都标为尚未确认。"],
          },
          decisionLead: [
            "I asked Nia whether the library could show the map if the recording crew agreed to a transfer. She covered a note about where they'd borrowed the microphone with the edge of her sleeve. ‘The routes are fine. Ask me before you put the whole notebook out.’ I made a copy with the two routes and left the notebook in its sleeve.",
            "我问妮娅，如果录音小组同意移交，图书馆能不能把地图摆出来。她用袖口挡住一条关于话筒是从哪儿借来的记录。‘路线可以。要摆出整本笔记，先问我一声。’我复印了一张只标着两条路线的地图，笔记本仍留在保护套里。",
          ],
          resolution: {
            index: 2,
            choice: {
              label: ["Offer the library the eligible reels and the route map", "提议移交符合条件的盘带和路线图"],
              consequence: ["With transfer permission, library staff can invite neighbors to help check the two possible locations.", "取得移交许可后，图书馆可以请街坊帮忙核对两个可能的地点。"],
            },
          },
          aftermath: [
            "Nia walked both routes after work. She came back with the name of a stairway that had disappeared during construction, and a note saying her memory of the walk might be from the following week. We added the name to the map and filed her warning beside it.",
            "下班后，妮娅把两条路线都走了一遍。她带回一处后来因施工拆掉的楼梯的名字，还附了张纸条，说她记着的那趟路或许是下一周走的。我们把名字补上地图，那条提醒也收在一旁。",
          ],
          outcomes: [
            [
              ["The gallery guide drew a dotted line between the two sites on a handout. Nia tried following it and found it took her through a locked service gate. She asked him to mark the gate and show the route they had actually walked separately.", "展厅讲解员在讲义上画了条虚线，把两处地点连起来。妮娅照着走了一次，发现中间有一道锁着的工作通道门。她请他把门标出来，再另画一条他们亲自走过的路线。"],
              ["They took the revised sheet to the woman who led the Saturday walking group. She set aside fifteen minutes on the next walk for the detour and asked Nia to come tell the group which turns they could find in the old notes.", "他们把改好的讲义拿给星期六步行小组的领队。她在下一次活动里留出十五分钟给绕路的那段，请妮娅也来讲讲，哪几个转弯在旧笔记里找得到。"],
            ],
            [
              ["Nia brought the field notes to her next appointment and laid them beside the reel times. A break between entries was just long enough for somebody to walk from the depot to the viaduct. She asked for a copy of the page with the break still visible.", "妮娅下次赴约时带了实地笔记，摊在盘带的时间记录旁。两条记录之间的间隔，刚够从车库走到高架桥。她要了一张那页的副本，让中间的空档也留在上面。"],
              ["She and the engineer timed the walk with a bag the size of the crew's kit. He held a gate for her on the way back. At the listening desk she added both times and a note about the help she had had on the return trip.", "她和工程师拿了个跟录音组器材包差不多大的袋子，沿路走了一遍计时。回程时，他替她扶着一道门。回到试听服务台，她把两次的用时都补上，又注明回程有人替她扶门。"],
            ],
            [
              ["A library visitor saw the stairway on the new route map and asked Nia if it had been above or below the bus stop. She showed him the note about when she might have walked there. He offered to bring in photographs his father had dated on the back.", "一位图书馆读者在新路线图上看到那道楼梯，问妮娅，楼梯当时在公交站上头还是下头。她把那张提醒自己可能是另一星期走过那儿的纸条给他看。他说可以带几张照片来，父亲在背面写过日期。"],
              ["They met again at the library on his day off. The photographs settled which side of the stop the stairs had been on. Nia penciled the detail in beside the street name and kept both possible recording sites on the map.", "他休息那天，两人又在图书馆见面。照片能看清楼梯在车站哪一边。妮娅用铅笔把这个细节补在街名旁，地图上仍保留了两个可能的录音地点。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Read the envelope under the spool", "打开盘带下方的信封"],
        consequence: ["The original access instructions may conflict with what's on the inventory.", "最初的访问授权也许和清单上的写法不一样。"],
      },
      chapter: {
        title: ["Until I call", "等我打电话"],
        text: [
          [
            "A donor's daughter had asked to play her mother's interview at a memorial. In the inventory, Miriam Holt's tape was listed among the donated materials. Under the spool, folded small enough to fit the case, I found a note in the first person. ‘Keep this here until I call you. I'd like my children to hear some of it.’ The words ‘some of’ had been squeezed in above the line.",
            "一位捐赠者的女儿希望在追悼会上放母亲的访谈。入藏清单上，米丽娅姆·霍尔特的录音列在捐赠材料里面。盘带底下压着一张叠到刚能塞进盒子里的纸条，用第一人称写的：‘先放在这儿，等我给你打电话。我想让孩子们听一部分。’‘一部分’几个字是后来挤到行间的。",
          ],
          [
            "Her daughter June waited while Mel explained what a deposit was. Miriam had entrusted the station with the tape as a physical object. We couldn't find a release for the recording. June rested her hand on the cardboard case, then pulled it close enough to read the numbers on the spine. ‘I don't need to know what she said about me,’ she said. ‘I want to remember what her voice sounded like.’",
            "她女儿琼耐心听梅尔解释什么叫寄存。米丽娅姆把实体磁带托付给了电台，我们却找不到同意使用录音的授权书。琼把手放在纸盒上，随后将它拉近，看清盒脊的编号。‘我不用知道她说了我什么。’她说，‘我就是想记起她的声音。’",
          ],
          [
            "The station's call logs and release forms were down the hall in a desk no one wanted to move. June had also brought a bag of family recordings. She pulled out a cassette with a sticker that said BIRTHDAY, BACK PORCH. The label was in her mother's hand. I asked if she knew who else we would hear on it. She sat down to think.",
            "电台的通话记录和授权书还在走廊尽头，收在一张没人愿意搬的书桌里。琼也带来一袋家庭录音，从中抽出一盒贴着‘生日，后门廊’的磁带。标签是她母亲写的。我问她知不知道还能在里面听见谁。她坐下来想。",
          ],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Trace the terms of Miriam's original deposit", "查米丽娅姆当年的寄存条款"],
            consequence: ["The hearing will see what she authorized and what remains unresolved.", "听证会上将查明她授权的范围，以及还有哪些问题悬而未决。"],
          },
          hearing: [
            [
              "Mel and I found the receipt in the desk. It stated that a staff member could make a copy for preservation. A margin note referred us to the note in the box. In the next folder we turned up a call slip, but the name Holt on it belonged to someone arranging an entirely different interview. I brought a chronology rather than a release form.",
              "我和梅尔在书桌里找到了收据，上面写着工作人员可复制一份以供保存。页边的备注让我们去看盒里的纸条。下一个夹子里找到一张电话留言，写的也是霍尔特，却是另一个人来约完全不同的一场访问。我带到听证会的是一份时间线，授权书依旧没有找到。",
            ],
            [
              "June looked down at the dates while the chair explained the restriction. ‘You can do a copy so it doesn't deteriorate?’ she asked. Mel said yes. When the chair said they had to postpone access, June moved her chair a little closer. ‘Please tell me who I would call after you move.’",
              "主持人解释访问限制时，琼低头看着那些日期。‘你们能做一个副本，免得录音毁了？’她问。梅尔说可以。听到目前只能暂缓开放时，琼把椅子往桌边拉近了一点。‘请告诉我，搬走以后我该打电话找谁。’",
            ],
          ],
          proceed: {
            label: ["Add a preservation-only restriction to the file", "把仅限保存的规定补进档案"],
            consequence: ["The interview can be copied for preservation under its receipt, with listening access on hold.", "录音可按收据授权复制保存，试听暂缓。"],
          },
          decisionLead: [
            "June tried the extension printed on an old station receipt. We heard the disconnected tone through her phone. Noah took out the sample transfer list and added a box for the desk that would answer questions about items staying at the university. He read its heading aloud to June and waited while she wrote it down.",
            "琼试着拨了电台旧收据上印的分机号。手机里传出号码停用的提示音。诺亚拿出移交清单样表，添了一栏，注明大学留存的材料该向哪个柜台查询。他把栏目的名称念给琼听，等她记下来。",
          ],
          resolution: {
            index: 2,
            choice: {
              label: ["Offer transfer with a contact for records that stay", "提出移交，并为留存档案注明查询联系人"],
              consequence: ["The library takes eligible material after consent and tells families where to ask about restricted university records.", "图书馆征得同意后接收符合条件的材料，并告诉家属该向哪里查询大学留存的受限档案。"],
            },
          },
          aftermath: [
            "June kept the reference number in the address book she'd used to invite people to the memorial. When she sent me a photograph of the page, I saw she'd left out the letters at the front. I asked her to put them in so someone at a different desk could tell which catalog to search. She went looking for a smaller pen.",
            "琼把档案编号记在了联系追悼会来宾用的通讯录里。她把那一页拍给我，我发现她没写编号开头的字母。我请她补上，这样换一个柜台接电话，也知道去哪个目录里查。她去找了一支笔尖细一点的笔。",
          ],
          outcomes: [
            [
              ["After her visit to the exhibit, June asked if the date of the preservation copy also appeared on the receipt. We checked the two records together. The receipt carried the day her mother had brought the reel in. The copy had been made years later.", "参观完展览，琼问保存副本的日期是不是也写在寄存收据上。我们一起核对了两份记录。收据写的是她母亲送来盘带那天，副本是多年以后才做的。"],
              ["June used two lines in her address book for the dates. She called her aunt that evening to check which trip to campus she remembered, and brought back a note for us to keep with the receipt if we had room.", "琼在通讯录上用了两行来记这两个日子。那天晚上她打电话问姨妈，记得是哪一次去校园，回来时带了一张纸条，说有地方的话可以跟收据放在一起。"],
            ],
            [
              ["A new member of staff sent June a copy of the university's listening application when she asked about the preservation file. She brought it to me with the receipt number written across the top. She wanted to know whether filling it in would make a request in her mother's name.", "琼来问保存档案的事时，一位新来的工作人员发给她一份大学的试听申请表。她拿着表来找我，页首写了收据编号。她想知道填了它，会不会变成以母亲名义申请。"],
              ["I took her to the desk that handled preservation queries. June asked the clerk to write the office hours beside the number in her book. She could make a call before work on Thursdays and would call that desk directly from then on.", "我陪她去了处理保存档案查询的柜台。琼请办事员把办公时间写在她通讯录的编号旁。她星期四上班前有空打电话，往后就可以直接找这个柜台。"],
            ],
            [
              ["June tried the permanent contact from the library desk a month after transfer. The university clerk found the receipt by the full number but asked her to repeat which collection had moved. June read out the library's name for it, and the clerk added that name to the referral sheet.", "移交一个月后，琼从图书馆柜台试拨了那个长期联系号码。大学的办事员用完整编号找到了收据，又请她说一遍移走的那批档案叫什么。琼念出图书馆用的名称，办事员把它补在转介表上。"],
              ["Noah asked if she would read the new referral sheet from a visitor's chair. She moved the university number to the top of her copy and passed it back. He made the same change on the sheet that went behind the desk.", "诺亚请她坐在来访者的位置读一遍新版转介表。她把自己那份上的大学号码移到最上头，又递还给他。他照着改了放在柜台后面的那份。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Help June clear part of the family tape", "帮琼确认家庭磁带中哪一段能用"],
            consequence: ["A separate recording may give June something she can play at the memorial.", "如果另一段录音获得许可，琼就有一段声音可以在追悼会上放。"],
          },
          hearing: [
            [
              "June listened to the birthday cassette on our equipment. She recognized her aunt's voice before she recognized Miriam's. With her aunt's approval, she chose a short extract of the two of them counting out birthday candles. Her brother, who'd made the home recording, gave her permission to play that extract at the memorial. At the hearing June held up the handwritten agreement so the chair could see the event date on it.",
              "琼用我们的设备听了生日磁带。她先认出了姨妈的声音，然后才认出米丽娅姆。姨妈同意后，她选了两人一起数生日蜡烛的一小段。她哥哥是当年录音的人，同意她在追悼会上放那一段。听证会上，琼举起手写的同意书，让主持人看清上面的活动日期。",
            ],
            [
              "‘That tape goes home with you,’ Mel said, writing its title on a loan receipt. ‘We'll make you a copy of the cleared part.’ June slid the Night Window box nearer to Mel as she rose. ‘Let me know where this one ends up,’ she said, then carried the birthday tape out of the room.",
              "‘这盒带子你带回家。’梅尔说着在借用凭条上写下它的标题。‘我们把获准播放的那段给你复制一份。’琼起身，把夜窗的录音盒推近梅尔。‘这盒最后去了哪儿，也告诉我一声。’说完，她拿着生日磁带出了房间。",
            ],
          ],
          proceed: {
            label: ["Log the memorial permission separately", "单独登记追悼会播放许可"],
            consequence: ["The family extract has its own permission and the university interview's restriction stays in force.", "家庭录音的节选有自己的许可，大学馆藏访谈仍按原有限制处理。"],
          },
          decisionLead: [
            "June asked me to put the memorial date on the envelope for her copy. Mel had found a receipt permitting preservation of the station interview, so we made a separate slip for that job and clipped it to the station box. I read both labels back to June before she left. She asked me to add the year to hers.",
            "琼请我在装她那份副本的信封上写明追悼会日期。梅尔找到了准许复制电台访谈以供保存的收据。我们另开了一张保存工单，夹在电台的录音盒上。琼离开前，我把两张标签都念给她听。她请我在她那张上补上年份。",
          ],
          aftermath: [
            "Some time after the memorial, June sent me a photograph of the cassette beside a platter of sandwiches. She said that when the voices reached eighteen candles her aunt had corrected the count from her seat. I printed the photo for Mel after checking that June meant it for us both.",
            "追悼会过了一段时间，琼发来一张照片。磁带摆在一大盘三明治旁边。她说，录音里数到十八根蜡烛时，姨妈在座位上纠正了数字。我问清琼的意思是给我们两人看，才把照片打印出来给梅尔。",
          ],
          outcomes: [
            [
              ["A cousin asked June whether the cassette used at the memorial could fill the gap she had seen at the exhibit. June called the relatives who had agreed to the memorial playback. Two remembered saying yes because they knew who would be in the room.", "一位表亲问琼，追悼会用过的那盘磁带，能不能填上展览里她看到的空缺。琼打电话给同意在追悼会上播放的亲人。其中两人记得，当初答应是因为知道屋里会坐着谁。"],
              ["June kept the family extract at home. At the next family meal she brought the cassette in its case, with the agreed start and stop marks on a card inside, so the aunt who kept it would know what had been played.", "琼把那段家庭录音留在家里。下一次家里聚餐，她把装在盒里的磁带带去，盒内的卡片写着大家同意的起止位置，好让保管它的姨妈知道当时放了哪一段。"],
            ],
            [
              ["When supervised listening opened, a relative asked June to book the birthday extract for a family visit. June read back the wording of the memorial permission to him. Then she asked who he hoped would hear it and offered to put the question to the people on the tape.", "受监督试听开始后，一位亲戚请琼为家人来访预约试听生日录音的选段。琼把追悼会授权的原话念给他听，又问他想放给谁听，说可以去问问录音里的人。"],
              ["It took three calls to reach her aunt. They agreed to get together at her house and look through the old birthday photographs. June left the cassette at home that evening. Her aunt started with a picture that showed who had brought the cake.", "琼打了三次电话才找到姨妈。她们约在姨妈家见面，看看从前的生日照片。那天晚上琼把磁带留在家里。姨妈先找出一张照片，上面能看出是谁带来的蛋糕。"],
            ],
            [
              ["After the library put up June's collection note, a relative asked if the birthday recording was in the transferred boxes. June took the memorial permission slip to Noah and showed him the name they used for the family cassette. He helped her check that both desks could tell which item the caller meant.", "图书馆发布琼写的馆藏说明后，有位亲戚问生日录音是不是在移交的那些箱子里。琼把追悼会的许可单拿给诺亚，指给他看家里管那盘磁带叫什么。他帮她核对了两边的柜台能不能弄清来电者问的是哪一份录音。"],
              ["June rang her relative on the way home. She had decided to keep the cassette with the family and asked him to help put the names of the people they could recognise on a separate sheet for her aunt.", "回家的路上，琼打电话给那位亲戚。她决定把磁带留在家里保管，请他帮忙另写一张纸，把他们能认出声音的人名记下来，给姨妈留着。"],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ["The afternoon listening session", "下午的试听听证会"],
  decision: {
    title: ["Three places to put the key", "钥匙交到哪里"],
    text: [
      [
        "The chair let the assistant who'd brought the orange collect the empty cups. Then she put a floor plan on the table. The university gallery could show a small set of excerpts whose rights we'd verified. The original recordings would stay in closed storage, with money for preservation and a public catalog. The curator could pay people to review interpretation and context. His invitation gave the opening date as four weeks from Friday.",
        "主持人等带橙子的助理收走空杯，才把一张平面图放上桌。大学展厅可以播放一小批权限核实过的选段。原件继续放在封闭库房，有经费做保存，也有公开目录。策展人可以付费请人核查解读和背景资料。他在邀请函里把开幕定在从本周五算起的四周后。",
      ],
      [
        "There was a second plan for a university reading room. Listeners could apply to hear longer recordings in person within each contributor's permissions. In that budget the preservation line was still there. What moved was the exhibition money. It would pay for a trained attendant and regular appointment hours. Once the attendant went home, Mel would be the only person with a key.",
        "第二套方案是在大学设阅览室。听众可以申请到现场听更长的录音，范围以各位提供者准许的为限。那份预算里也列了保存经费，调动的是展览经费，改用来聘一名受过培训的管理员，开设固定的预约时段。管理员下班后，只有梅尔手上有钥匙。",
      ],
      [
        "Noah unfolded the public library's offer. It covered the deposit agreements that could be transferred with permission and gave the city library a grant to train staff and prepare the new space. Contributors could choose what traveled. The other items would stay under university protection. A sealed preservation copy of each transferred digital file would stay there, too. I thought Noah was done, but he moved his finger down the table and asked for my pencil. ‘Show me where they sign.’ The chair said she wanted my recommendation first.",
        "诺亚展开公共图书馆的接收方案。征得许可后可移交的寄存协议都列在里面，资助款给市图书馆，用于培训员工和准备新场地。提供档案的人可以决定哪些东西随同移交。其余材料继续由大学保护，移交的数字文件也会在大学各留一份封存的保存副本。我以为诺亚说完了，可他沿桌面往下点了点，向我借铅笔。‘给我指一下，他们在哪儿签字。’主持人说，要先听我的建议。",
      ],
      [
        "I took the creased note from my pocket. The woman on the first reel had asked us to keep a pause where it was. I could still do that before I clocked out. I tried to picture that same woman walking in twenty years from now to ask for her recording. In each of the plans on the table, she would be walking up to a different desk.",
        "我从口袋里摸出那张皱巴巴的纸条。第一盘录音里的女人请我们把一段沉默留在原处。我今天下班前还能把这件事做了。我试着想象，二十年后，她走进来要听自己的录音。桌上三套方案，每一套都会把她带到不同的柜台。",
      ],
    ],
  },
  resolutions: [
    {
      label: ["Mount the exhibit with verified excerpts", "展出已核实授权的录音选段"],
      consequence: ["The university opens a public exhibit and preserves the full recordings in closed storage.", "大学向公众开放展览，完整录音留在封闭库房保存。"],
    },
    {
      label: ["Fund supervised listening at the university", "拨款在大学开设受监督的档案试听"],
      consequence: ["Listeners apply for access to longer recordings under each contributor's terms.", "听众可以申请试听较长的录音，开放范围依各提供者的条款而定。"],
    },
    {
      label: ["Offer transfer to the public library", "提出将档案移交公共图书馆"],
      consequence: ["The city library will take custody of eligible materials once contributors agree to the move.", "征得档案提供者同意后，由市图书馆接管符合条件的材料。"],
    },
  ],
  endings: [
    [
      {
        title: ["A question in the gallery", "展厅里的一问"],
        text: [
          [
            "We opened with a cleared recording of two other kitchen workers describing the start of their shift. The curator had planned to lay their voices over a loop of pots and dishes. Teresa came to review the caption and saw the empty space left for the background audio on his plan. ‘The plates did enough work the first time,’ she said. He gave her his pen so she could put a line through it herself.",
            "展览开场放的是另外两名食堂员工回忆上工的录音，已经取得授权。策展人原打算给他们的声音叠一层循环播放的锅碗响动。特蕾莎来审核说明牌，看到方案里留给背景音的一处空白。‘盘子头一回就够忙了。’她说。他把笔递给她，让她自己划掉那一项。",
          ],
          [
            "On opening night a student asked why the speakers in the exhibit couldn't tell her everyone who'd stayed during the strike. Teresa handed her a fresh pair of ear pads. ‘If they didn't see us all,’ she said, ‘what could they tell you?’ The student reached for a notebook and opened it before she put on the headphones.",
            "开幕当晚，一名学生问，展览里说话的人为什么讲不全罢工时留下来的都是谁。特蕾莎递给她一副新的耳机套。‘如果他们没看见我们所有人，’她说，‘能告诉你什么呢？’学生拿过笔记本，先摊开它，再戴上耳机。",
          ],
          [
            "The final caption left a space for names verified by the recorded speakers and a date for the last review. I expected Teresa to read it again as we were leaving. Instead she stood by the door until the student had finished, so she could ask what she'd heard.",
            "最终版说明牌预留了位置，好补上经受访者确认的名字，也标了最近一次审核的日期。临走时，我以为特蕾莎会再读一遍说明牌。她却一直在门边等那名学生听完，好问她都听见了什么。",
          ],
        ],
      },
      {
        title: ["The request in two names", "写了两个名字的申请"],
        text: [
          [
            "Camila brought her mother to the new listening room on a Friday. Our first attendant wore the key on a cord normally used for a whistle. She showed them how to put their items in the lockers and asked why two names appeared on one appointment. Teresa pushed the form closer. ‘She wants to know where I was,’ she said. ‘I want to hear who asked me.’",
            "周五，卡米拉陪母亲来到新试听室。第一位值班员把钥匙挂在一根平时用来挂哨子的绳上。她教两人把东西放进储物柜，又问为什么一个预约时段填了两个名字。特蕾莎把表推近一点。‘她想知道我当时在哪儿，’她说，‘我想听听是谁问我的。’",
          ],
          [
            "Teresa initialed a line allowing her daughter to hear one minute of the interview with her. It began twenty seconds before the clatter of the dishes. There was enough time to hear the interviewer ask a question and then ask it again, a little louder. Camila reached for the pause button. Her mother put out a hand toward hers and let it hover until Camila had drawn back on her own.",
            "特蕾莎在一行许可旁签了姓名首字母，同意女儿和她一起听访谈中的一分钟。片段从盘子响动前二十秒开始。足够听见访问者问一个问题，又提高一点声音问了一遍。卡米拉伸手要按暂停。母亲把手伸向她的手，在半空停住，等卡米拉自己收了回去。",
          ],
          [
            "At the end of the appointment, Teresa made us go back to the start. ‘We missed something,’ she said. She put a finger against her own chest when we heard the person in the recording take a breath to ask a question back. The attendant left the machine running for the rest of the approved minute.",
            "预约时段快结束时，特蕾莎让我们回到开头。‘漏听了一点。’她说。录音里的人吸了一口气，要反问一句时，她用手指点了点自己的胸口。值班员让机器继续转，把获准试听的一分钟剩下的部分放完。",
          ],
        ],
      },
      {
        title: ["At the library after supper", "晚饭后的图书馆"],
        text: [
          [
            "The public library held its first description workshop after supper so that kitchen workers could come off shift. We used fresh pencils and kept the original records in their sleeves. Teresa had consented to the transfer. She had also agreed to let the room see the short section of the transcript she wanted to talk about. She read it quietly to herself before she passed it to the man beside her.",
            "公共图书馆把第一次档案说明工作坊安排在晚饭后，好让食堂员工下班过来。我们用新铅笔，原始记录都留在保护套里。特蕾莎已经同意移交，也允许屋里的人看她想谈的那一小段文字稿。她先低声读给自己听，才把它传给旁边的男人。",
          ],
          [
            "He'd come to help check dates and had brought a folded union bulletin. He remembered the strike as beginning on a Saturday. Teresa asked if he was thinking of the march, and he turned the bulletin so they could both see it. They spent most of the session working out which Saturday each of them meant.",
            "他来帮忙核对日期，带了张折起来的工会简报。他记得罢工是在周六开始的。特蕾莎问他，想的是不是游行那天。他把简报转了个角度，两人都能看清字。工作坊大半时间，他们都在弄明白彼此说的是哪一个周六。",
          ],
          [
            "By eight, Noah was putting the chairs away. Teresa left him the pencils and took an extra notice to hang in the break room. Halfway up the steps she called back to ask if we'd ever hold a session in Spanish. Noah put the stack down. He had to ask her to repeat the date she suggested.",
            "快到八点，诺亚开始收椅子。特蕾莎把铅笔留给他，多拿了一张通知，打算贴到员工休息室。她走到台阶中间，回头问以后会不会办西班牙语专场。诺亚放下手里的椅子，只好请她把建议的日期再说一遍。",
          ],
        ],
      },
    ],
    [
      {
        title: ["Seven seconds of wall space", "给七秒钟留一面墙"],
        text: [
          [
            "The curator cut a section of foam board to hang between the two listening stations. He'd thought about leading with the disputed phone call. The station's permission covered the brief broadcast only, and the danger of leaving a new audience with the old impression was plain. We used another cleared call about the clinic and devoted seven seconds of wall space to a text explaining that a rumor was edited into an apparent statement of fact.",
            "策展人裁了块泡沫板，准备挂在两处试听台之间。他原来想用那通有争议的电话开场。电台当初只获准短暂播出，若再放出来，新听众很容易重拾原先的误解。我们选了另一通有授权的诊所来电，再把那七秒录音的事写成墙上的说明，讲一则传闻如何被剪成了听上去确定无疑的事实。",
          ],
          [
            "Eli came to look before the doors opened. She stopped in front of the description we'd put up in place of the disputed audio. ‘That's where my edit goes,’ she said. She moved her hand through the air until it found the gap between the sentence and what a reader might assume had happened next.",
            "开门前，伊莱来看了一眼。她在代替争议录音展出的那段文字说明前停住。‘我的剪口就在这儿。’她说。她的手在空中挪了一下，落在句子与读者可能会想象出来的下文之间。",
          ],
          [
            "On my way out, I passed a man waiting for his son to finish reading. ‘We used to do that in the paper,’ the man said when the boy pointed at the caption. The boy asked how often. I looked across the room for Eli, but she was already there beside them.",
            "离开时，我经过一个等儿子看完说明的男人。男孩指着说明牌，那位父亲说：‘我们以前办报，也这么干过。’男孩问有多经常。我隔着展厅找伊莱，她已经站在他们身边了。",
          ],
        ],
      },
      {
        title: ["The law school's headphones", "法学院的耳机"],
        text: [
          [
            "A law student was our first visitor to request the clinic materials. She wanted the unedited calls for a seminar paper on public services. We had permission to preserve the disputed call and a release covering its original broadcast. The full recording also contained details that could identify the caller. The student looked at the headphones I'd just unpacked, a spare set from her own law school's media room. ‘Is there another part I could hear?’ she asked.",
            "第一位申请查阅诊所材料的是法学院学生。她在写公共服务的研讨课论文，想听没剪过的来电。有争议的那通电话，我们获准保存，也有一份涵盖当年播出的许可。完整版里还有可能暴露来电者身份的细节。她看了看我刚拆包的耳机，认出是从她法学院媒体室借来的备用耳机。‘还有别的片段可以听吗？’她问。",
          ],
          [
            "She listened to a cleared recording of the show's opening and read the public description of the disputed excerpt. She wrote ‘clinic closed’ in her notebook, then drew a line below it and added ‘caller reports what she heard at stop.’ After another minute she asked whether we could find the clinic's published opening hours. I set out the campus directory for that year. Its date surprised both of us.",
            "她听了获准播放的节目开场，又读了争议选段的公开说明。她先在本子上写‘诊所关门’，又在下面画线补了句‘来电者转述在车站听到的消息’。又过了一会儿，她问能不能找到诊所当时公布的接诊时间。我把那一年的校园名录摆出来。上面的日期让我们俩都有些意外。"
          ],
          [
            "She stayed until the attendant reminded us of the appointment behind hers. On the way out she asked for the catalog citation and wrote it down in the space she'd saved for the raw audio. In the margin she drew an arrow to the directory. The next listener had come for a recording of a dance band.",
            "她一直坐到值班员提醒，下一位预约者已经到了。走之前，她问我目录条目怎么引用，把编号写进原先给原始录音留的位置，又在页边画了个箭头指向校园名录。下一位来试听的，是想听一段舞会乐队的录音。",
          ],
        ],
      },
      {
        title: ["A volunteer's first shift", "志愿者的第一个班"],
        text: [
          [
            "When the library received the station's eligible broadcasts, the first volunteer came in carrying a cutting from a local newspaper. His grandfather had been a porter at the clinic. He'd found the same closure rumor in an old letter to the editor. Noah lent him a soft weight to hold the cutting down. It curled anyway.",
            "图书馆接收电台那些符合移交条件的节目后，第一个来帮忙的志愿者带来一张本地报纸的剪报。他爷爷以前是诊所的运送员。他在一封旧的读者来信里找到了同一则关门传闻。诺亚借他一个软镇纸压住剪报，纸边还是卷了起来。",
          ],
          [
            "We could link the public catalog to the letter and mark both accounts as reports of the rumor. The original call with identifying details had stayed at the university. Noah showed him the notice so he'd know why the library couldn't play it at the desk. He took a picture of the notice to send to his mother, who'd told him years ago the clinic had been open.",
            "我们可以让公开目录关联那封来信，并把两份记录都标为对传闻的转述。含有身份信息的原始来电留在了大学。诺亚把告示给志愿者看，说明为什么图书馆不能当场播放。他拍下告示发给母亲。母亲多年前就告诉过他，诊所当时还在开。",
          ],
          [
            "An hour later, the volunteer was trying to flatten a register of program schedules. Eli sat across from him and held down the other corner. ‘Would you like me to read you what we've written so far?’ he asked her. She slid her chair over until she could look at the page with him.",
            "一小时后，志愿者正想把节目表的登记簿压平。伊莱坐在对面，替他按住另一角。‘要我把现在写好的读给您听吗？’他问。她把椅子往他旁边挪了挪，直到能同他一起看清那页。",
          ],
        ],
      },
    ],
    [
      {
        title: ["The sound reaches the square", "声音到达广场"],
        text: [
          [
            "The engineer had already made a small sign for the East Viaduct. On the afternoon of the exhibit installation, he set it on our table with the words ‘Foundry Horn’ facing the wall. On a walk with Nia he'd seen what remained of the old depot entrance. The steps alone could have put a microphone in either place. ‘Can it go here with the map?’ he asked, meaning the sign. Nia turned it over in her hands.",
            "工程师早就给东高架桥做了块小牌子。布展那天下午，他把牌子搁在桌上，让‘铸造厂汽笛’那一面朝墙。他和妮娅出去走了一趟，看到了旧电车库入口的遗迹。单凭台阶，两处都可能是当年架话筒的地方。‘这个可以放这儿，跟地图一起吗？’他问的是牌子。妮娅拿起来翻看。",
          ],
          [
            "We played the crew's recording with a caption identifying the sound as uncertain. The rights for the field recordings had been straightforward to clear. Writing the caption had taken longer. A printed copy of the catalog's old label went under the map with its year and a handwritten note from Nia about reusing cases.",
            "展览播放了小组那段录音，说明牌明示声源还无法确定。实地录音的授权很快就办妥了，说明文字花的时间反倒更长。我们把目录用过的旧标签印出一份，注明年份，放在地图下方；旁边还有妮娅的一句手写说明，说的是录音盒当年反复用。",
          ],
          [
            "After the doors opened, a child came in from the square and announced that the sound was a train. A man with a cane said the bell sounded like one at his old school. The engineer drew up a chair. He asked the child which part sounded like a train and found her a finger's worth of room on the map to point.",
            "开门以后，一个孩子从广场进来，张口就说那是火车的声音。拄拐杖的男人说，钟听着像他以前学校里的那口。工程师拉来一把椅子，问孩子哪一段像火车，又在地图上给她空出能伸一根手指的位置，好让她指给大家看。",
          ],
        ],
      },
      {
        title: ["Through the whole reel", "从头听完整盘带子"],
        text: [
          [
            "Every seat in the listening room was taken when Nia came in carrying her notebook. She had booked the last appointment. We started the cleared reel before the horn and kept it running after the bell. Several minutes later there was an interval with a steady sound underneath it. She asked me to bring the playback down a little.",
            "妮娅拿着笔记本进来时，试听室已经坐满了。她约的是最后一个时段。我们从汽笛响起之前开始放那盘获准试听的录音，钟声过了也继续放。几分钟后，有一小段间隙，底下有个平稳的声音。她让我把音量调小一点。",
          ],
          [
            "She'd thought it was an engine. At a lower volume it sounded like air blowing through a gap in the window. She sat back. I'd penciled in three lines of notes, headed ‘comparisons.’ Below them she wrote the first and last minute she'd listened to. ‘Next time I want to start there,’ she said, touching the first number, ‘and see how quickly I think it's a window.’",
            "她原先以为是引擎。音量一低，又像风穿过窗缝。她靠回椅背。我在纸上用铅笔写了三行，标题是‘比对’。她在下面补上这次开始和结束试听的时间点。‘下次我想从这儿开始，’她点了点第一个数字，‘看看过多久我就会觉得它像扇窗户。’",
          ],
          [
            "Outside the room, the night attendant was reading a magazine with his finger folded between two pages. He checked our equipment back in. Nia asked to reserve the same appointment next week. He wrote her name down, and I heard her say she'd bring the engineer with her if he could get off work in time.",
            "试听室外，晚班管理员正在看一本杂志，手指夹在两页之间。他给我们办了设备归还。妮娅问下周能不能还约这个时段。他记下她的名字。我听见她说，要是工程师来得及下班，她就带他一起来。",
          ],
        ],
      },
      {
        title: ["Local knowledge", "街坊知道的事"],
        text: [
          [
            "Once the recording crew had signed the transfer forms, Noah unpacked the reels and put a neighborhood map low on the wall where children could reach it. Nia helped mark the viaduct and the depot as possible sites. Soon the neighbors had filled in a playground, a demolished hotel and the place a busker liked to stand. I brought a pair of headphones. Nia stayed to check which streets still had the same names.",
            "录音小组签完移交同意书，诺亚拆开装盘带的箱子，把街区地图贴得低低的，连孩子都够得着。妮娅帮忙标出两个可能的地点：高架桥和电车库。没多久，街坊又添上一处游乐场、一家已经拆掉的旅馆，还有一处街头艺人喜欢站的地方。我带了副耳机。妮娅留了下来，核对哪些街道还用着原名。",
          ],
          [
            "An older woman traced the streetcar route with a fingernail. She'd worked in the depot's dispatch office and told us the brass bell went from there to a school after the depot closed. Noah found a date for the school's purchase in a council bulletin. He pointed to it. She moved her glasses off the top of her head, read the date, and asked us to find the minutes from the year before.",
            "一位老太太用指甲沿着电车线路划过去。她在车库调度室干过，说车库一关，那口铜钟就转给了一所学校。诺亚在市政公报里翻到了学校买钟的日期，指给她看。她把眼镜从头顶推下来，读完日期，请我们找出前一年的会议纪要。",
          ],
          [
            "I entered her account as a new lead with her permission. She'd brought her grandson and he wanted a copy of the map for the walk home. I watched them wait while the printer warmed up. He started to tell her how he thought the walk went. She asked him to pick where they would start.",
            "我征得她同意，把这段回忆记成一条新线索。她带了孙子来，孩子想复印一张地图回家路上用。我看着他们等打印机预热。他开始讲自己觉得应该怎么走。她问他打算从哪里走起，由他来挑。",
          ],
        ],
      },
    ],
    [
      {
        title: ["A blank in the playlist", "播放清单上的空位"],
        text: [
          [
            "The exhibit producer had marked Miriam's interview in an early playlist because the inventory listed it under ‘Donations.’ He came to me when he discovered the recording was still restricted. There was a gap of four minutes in the plan. He asked whether we could fill it with a different voice. On his desk the number of seconds assigned to each person made a neat column.",
            "展览制作人最早在播放清单里勾了米丽娅姆的访谈，因为入藏清单把它列在‘捐赠’项下。发现这份访谈还受限制后，他过来找我。原方案空出四分钟，他问能不能换一个人的声音填上。他桌上列着每人占多少秒，排得整整齐齐。",
          ],
          [
            "We put up a short statement about how recordings end up in an archive and who can give permission to use them. Miriam's name and story stayed in her file. One Sunday June came by and read the statement twice. She asked whether the staff member standing near the door could tell her what the date on her mother's preservation copy was. I said I could find that for her.",
            "我们贴了一段简短说明，讲录音是怎么进档案馆的，以及谁有权准许使用。米丽娅姆的名字和故事留在她的档案里。一个周日，琼过来把说明看了两遍。她问站在门边的工作人员能不能告诉她，母亲的保存副本是哪天做的。我说可以替她查。",
          ],
          [
            "She waited beside an empty pair of headphones. When I came back with the date she took a photograph of the screen I'd shown her. On her way out she passed the headphones to a woman who had been waiting to use them and helped her untangle the cord.",
            "她在一副暂时没人用的耳机旁等我。我查到日期回来，把屏幕转给她看，她拍了张照片。出去时，她把耳机递给一位等着试听的女士，又帮她解开缠在一起的耳机线。",
          ],
        ],
      },
      {
        title: ["Revise and resubmit", "修改后重新递交"],
        text: [
          [
            "The university's new application form asked how many minutes of a recording the listener wanted. A student had entered four for the Holt interview. He was writing about families who had taken part in local radio. I called him before he walked across campus. He came over anyway and set the form on the desk. ‘Is there something I can ask for?’ he said.",
            "大学新申请表要试听者填写想听多少分钟。有名学生在霍尔特访谈那栏填了四分钟。他在写一篇关于参与地方广播的家庭的文章。我趁他还没走过半个校园就给他打了电话。他还是来了，把表搁在桌上。‘有什么是我能申请的？’他问。",
          ],
          [
            "The restriction on Miriam's interview still stood. We could give him a redacted inventory of the station's records and permission forms from interviews whose contributors had agreed to release them. The student opened his laptop and rewrote his request while I brought him the first batch. His new question was how the terms on the forms had changed over time.",
            "米丽娅姆访谈的限制仍然有效。我们可以提供电台档案去掉敏感信息后的目录，还有来自已同意公开访谈者的授权表格。学生打开电脑，趁我去拿第一批材料，重写了申请。他的新问题是：授权书上的条款这些年是怎样变化的。",
          ],
          [
            "He came back to the desk with a form from 1989. The line for ‘purpose’ was so short that the contributor had written around the edge. ‘Can I stay another half hour?’ he asked. The room was empty. I showed him which clock the appointments ran by and checked whether we'd have to leave before his bus.",
            "他带着一份一九八九年的表格回到柜台。写‘用途’的那一栏太短，提供录音的人只能沿着纸边写。‘可以再待半小时吗？’他问。房间里已经空了。我指给他看预约按哪一只钟计时，又查了查，他那班公交开走前我们是否就得离开。",
          ],
        ],
      },
      {
        title: ["Which desk to call", "该打给哪个柜台"],
        text: [
          [
            "On transfer day, the barcode on Miriam's tape still sent you to the university inventory. There was no authorization to move it. The city library had received eligible material from the same production year and a request from somebody who'd heard that Night Window now lived on Noah's shelves. Noah asked me to come to a front desk shift and try following the request through.",
            "移交那天，米丽娅姆那盘带的条码仍指向大学的馆藏清单，因为没有获准移交。市图书馆收到了同一制作年度里符合条件的材料，也收到一份查阅申请，申请人听说夜窗已经搬到了诺亚的书架上。诺亚请我去前台值一个班，试着把这个申请一路查下去。",
          ],
          [
            "June stopped at the desk while we were there. Noah pulled a chair up beside his computer and gave her the permanent contact for the original. Then he asked what she would like people to know about her mother's connection to the station. She thought about it before writing two sentences for a collection note and agreeing to have them published under her own name.",
            "我们在的时候，琼到前台来了一趟。诺亚拉了把椅子到电脑旁，把原件的长期联系人给了她，又问她愿意让别人知道母亲跟电台有什么渊源。她想了一会儿，在档案说明里补了两句话，并同意用自己的名字发表。"
          ],
          [
            "At closing time I helped a librarian shelve the transferred boxes. Her shift had run over. She asked me to show her how to look up the note June had left. When I got to the right page, I took my hands off the keyboard. She wrote the link in a notebook she kept behind the desk.",
            "闭馆时，我帮一位馆员把移交来的箱子上架。她已经过了下班时间，又请我教她怎么查琼留下的说明。点进正确的页面，我把手从键盘上拿开。她把链接记进一本放在柜台后面的笔记本里。",
          ],
        ],
      },
    ],
  ],
} satisfies BookStory;

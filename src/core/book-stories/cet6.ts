import type { BookStory } from '../book-story-types';
import openingExpansion from './expansions/cet6/1';
import briefingExpansion from './expansions/cet6/2';
import missionExpansion from './expansions/cet6/3';
import hearingExpansion from './expansions/cet6/4';
import voteExpansion from './expansions/cet6/5';
import endingExpansion from './expansions/cet6/6';

export default {
  title: ['North of the Salt Line', '盐线以北'],
  expansion: [openingExpansion, briefingExpansion, missionExpansion, hearingExpansion, voteExpansion, endingExpansion],
  opening: {
    title: ['A Tide Mark Seven Years Late', '迟到七年的潮位'],
    text: [
      ['The first freezing rain of December found every loose seam in the roof of Nanbu Station. When you left home, five lines still ran through here. Now the board above the ticket window carried a single destination. After the funeral you had unpicked the lining of an old coat and found a brass key sewn inside, together with a ticket dated tomorrow. Your mother had chosen the coat you used to leave behind every time you went away.', '十二月的第一场冻雨钻进南埠站铁皮屋顶每一处松开的接缝。你离家时，这里还有五条线路。如今售票窗上方的牌子只剩一个地名。办完丧事，你拆开一件旧大衣的衬里，摸到缝在里头的黄铜钥匙，还有一张日期是明天的车票。母亲挑的是那件你每次出远门都留在家里的大衣。'],
      ['Auntie Su, the retired dispatcher, set a chipped bowl of rice porridge in front of you. “She said you could decide for yourself whether to take this on.” She waited until you had lifted the spoon. “She also said I was to feed you first.” You looked past her to the dark stripe across the wall. For years she had told children it was left by the painters. Now she held her bowl level with the ticket window. “The salt water came over the sill.”', '退休调度员苏婶把一碗白粥放到你面前，碗沿缺了一小块。“她说，这事接不接，由你自己决定。”她等你举起勺子才又开口，“还说得先让你吃饱。”你越过她的肩膀，看见墙上那道黑印。多少年来，她都跟小孩子说那是刷墙留下的。现在她把碗举到售票窗那么高。“盐水漫过了窗台。”'],
      ['Seven years earlier, the Port Authority had feared that the storm would leave its shipping channel clogged with silt. It planned to divert the first muddy surge into the abandoned salt ponds. The channel to the ponds crossed an inhabited stretch of low ground. Release was conditional on evacuation, and a clearance form duly acquired a stamp. Once the gate opened, seawater came round the back of the warehouses. Seventy-three households in temporary accommodation were missing from the original register. The compensation office used the same register. Tomorrow the council would decide what to do with the gate when the concession expired, and someone had attached that clearance form to the proposal.', '七年前，港务公司担心风暴过后航道积淤，打算把涨潮时涌来的第一股浑水引进废盐池。通往盐池的水道要穿过一段有人居住的低地。按规定，人撤齐才能放水，撤离完成单也照例盖上了章。闸门一开，海水便绕过仓房后身涌了进来。原先的名册漏掉了七十三户临时住户，赔付办公室沿用的还是那份名册。明天旧闸承包期满，议事会要决定它的去向，有人又把撤离完成单附在提案后面。'],
      ['The key turned in the lock of the cabinet beside the dispatch desk. Su broke the lead seal in your presence. Inside lay a narrow strip of tide paper in your mother’s hand. At 00:43, the landline was still answering. The clearance form was timed 00:40. “Put them closer,” Su said. You drew the two sheets together until the times were almost touching. There were four leads on the back of the tide paper, one to a line, in the cramped writing your mother used when there was somebody waiting for the telephone.', '钥匙插进调度台旁铁柜的锁孔，转得动。苏婶当着你的面拆了铅封。柜里躺着一截窄窄的潮纸，上面是母亲的字。零点四十三分，陆线仍在应答。撤离完成单的时间是零点四十分。“再靠近一点。”苏婶说。你把两张纸往一处挪，两个时间几乎贴在了一起。潮纸背面另有四条线索，一条占一行。有人等着用电话时，母亲的字就会挤成这样。'],
      ['“Why did she leave it here?” you asked. Su unwound the thread from the head of the key and unfolded a faded receipt for the withdrawal of a complaint. You knew the long dash your mother used to write between the month and the day. “The port said it couldn’t release the payroll loan while her complaint was open,” Su said. “She went to the lawyer three times. The week she signed, we got paid.” Your mother had kept asking for the names to be restored at every renewal. Only last month had she found out there would be a vote. Your spoon had slipped down into the bowl. Su held the paper by its dry edges while you fished it out.', '“她为什么一直把东西留在这儿？”你问。苏婶解开缠在钥匙柄上的线，展开一张褪色的撤诉回执。母亲写日期时，月和日之间的横线总拖得很长，你一眼就认了出来。“港务公司说，她不撤诉，那笔发工资用的贷款就拨不下来。”苏婶说，“她跑了三趟律师楼。签字那周，我们领到了工资。”后来每回续约，母亲都去问能不能把漏掉的名字补回去。直到上个月，她才知道这回能正式表决。勺子滑进了粥碗。苏婶捏着回执干燥的边角，等你把勺子捞起来。'],
    ],
  },
  openingChoice: {
    label: ['Go through the tide paper line by line with Auntie Su', '与苏婶逐行核对潮纸'],
    consequence: ['Take the carbon copy from the dispatch desk and leave the original in the cabinet for witnesses to inspect.', '从调度台带走复写件，把原纸留在柜里供见证人查验。'],
  },
  briefing: {
    title: ['The Key Opens One Door', '黄铜钥匙只开一扇门'],
    text: [
      ['The market stayed quiet the next morning. The wind outside the sea wall had changed, and the weather station brought the surge warning forward to dusk. The council had until the last train left to file an operating plan. Without it, the temporary barriers waiting upriver would be held at the checkpoint. Auntie Su found a handcart and began moving the waiting-room benches uphill. You stood at her desk and read the two times aloud to four people in succession.', '第二天早市上听不见叫卖。堤外变了风向，气象站把风暴潮警报提前到当晚黄昏。议事会必须赶在末班车离站前签发调度方案，否则等在上游的临时挡水板就过不了关。苏婶找来一辆手推车，把候车厅的长凳往坡上搬。你站在她的调度台旁，接连给四个人念了那两个时间。'],
      ['Wen Lu, the old ferryman, remembered running the crossing long after midnight. Cen wanted a second pair of hands at the gatehouse, where the backup cabinet might still contain the automatic record and her master’s notebook. An Qing, who had shared your desk in primary school, knew which children had been admitted without proof of residence. Dr. Luo listened until you finished, then asked, “Does it say who signed for whom?” Before you could answer, a second telephone rang.', '老渡工闻芦记得过了半夜船还在来回跑。阿岑想找个人陪她去闸房，备用柜里也许还留着自动记录和师父的工作本。小学同桌安晴知道哪些孩子没交居住证明就先入了学。罗医生等你说完才问：“单子上写了谁替谁签的字吗？”你还没来得及回答，第二部电话就响了。'],
      ['Su reached across you to pick it up. She would send volunteers to the other three places so the evacuation could go ahead. You had time to follow one crew and bring back its evidence yourself. At the door she pushed something soft into your bag: the old sleeve guards your mother used to keep ink off her cuffs. “You can decide what to do about your mother later,” she said. “Count the living first.”', '苏婶越过你的胳膊抓起听筒。志愿者会去另外三处，撤离照常进行。你只来得及跟一组人走，亲手带回那一处的证据。到了门口，苏婶把一团软东西塞进你的包里，是母亲用来防墨水蹭上袖口的旧袖套。“你妈的事，以后有工夫慢慢想。”她说，“先把活着的人点一遍。”'],
    ],
  },
  missions: [
    {
      choice: {
        label: ['Make the final ferry crossing with Wen Lu', '随闻芦跑最后一趟渡船'],
        consequence: ['Recover testimony from the crossing while other volunteers tend the original records at the gatehouse.', '你能带回渡船上的证词，闸房的原始记录由其他志愿者照看。'],
      },
      chapter: {
        title: ['Move the Scales to the Stern', '把秤挪到船尾'],
        text: [
          ['Wen Lu set an old salt scale in the stern. For twenty years he had weighed whatever somebody wanted taken across. Today the ferry carried damp blankets and a borrowed oxygen concentrator. The weight struck the gunwale with the sound of a knock at a front door. You hung a red lamp on the third piling downstream. Coming back you counted twenty-six steps, including the two you could still see beneath the water.', '闻芦把一杆旧盐秤搬到船尾。二十年来，别人要捎过河的东西，他都先称一称。今天渡船载的是潮被子和一台借来的制氧机。秤砣撞上船舷，像有人在敲家门。你去下游第三根护桩上挂了盏红灯，回来的路上数过二十六级台阶，最下面两级隔着水还看得见。'],
          ['Mr. Qin carried his wife onto a stretcher and ducked back into his flooded house for a biscuit tin full of rental agreements. Wen Lu took it from him at the end of the gangplank. “That mark was on the lid last time.” Qin rubbed the chalk mark with his thumb. “You kept telling me to put it down.” Wen Lu set the tin beside the stretcher. On the company invoice that crossing had carried nothing but sandbags. He had signed it himself. Three months of the crew’s wages had depended on the signature.', '秦师傅把妻子抱上担架，转身钻回进水的屋里，去拿装着租约的饼干盒。闻芦在跳板尽头接过盒子。“上回盒盖上就有这个印子。”秦师傅拇指蹭了蹭粉笔印。“你一路都叫我把它放下。”闻芦把盒子搁在担架边。那趟船在公司账上只运了防浪沙袋，签字的正是闻芦。船工能不能拿到拖欠了三个月的工钱，全凭他签那一下。'],
          ['With everyone aboard, Qin recognised the crossing on an old ticket. He had twisted a loose button off his coat while he waited. Then the siren had sounded twice and he had run to lift your mother’s telephone cable clear of the water. The ticket, the boat ledger and your carbon copy now corroborated one another. “I’ll put my name down,” he said, looking toward the docks where his son unloaded freight. His wife drew the blanket down from her mouth. “Ask him what happens when it goes up on the board.” Qin kept his thumb on the chalk mark while you explained.', '人都上了船，秦师傅认出一张旧船票上写的班次。等船时，他拧掉了外套上一颗松扣子。后来汽笛响了两遍，他跑过去替你母亲提起快要碰到水面的电话线。船票、船班账和你手里的复写件终于能互相印证。“我签名。”他说着，朝儿子卸货的码头望过去。妻子把毯子从嘴边拉下来。“问清楚，名字贴上公告栏会怎么样。”你解释时，秦师傅的拇指一直按着那道粉笔印。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Ask each household and collect signatures from willing witnesses', '逐户征得同意，请愿意露面的人签渡单'],
            consequence: ['The council can question the witnesses directly. Their employers can identify them too.', '议事会可以直接询问见证人，他们的雇主也会认出他们。'],
          },
          hearing: [
            ['Wen Lu remained standing beside the chair you had saved for him. He explained how the sandbags had been entered in the accounts, then folded the receipt into a long, narrow strip. “My father needed his medicine,” he said. Qin pulled a pencil from the string on the ledger. “And my door was number nine.” He corrected the signed manifest in his own hand before passing it up.', '闻芦站在你替他留的椅子边，一直没坐。他说清沙袋那笔账是怎么报的，接着把收款凭证折成长长的一窄条。“我爸等着买药。”他说。秦师傅从船账的系绳上抽出铅笔。“还有，我家是九号。”他在签过名的渡单上亲手改了门牌，才往前递。'],
            ['The port representative told Qin to report to the company tomorrow. Qin glanced at his son. You asked which office and whose name he should give at the door. The representative started over in a lower voice. You waited for the clerk to finish copying his first words before you let go of the manifest.', '港务代表让秦师傅明天去公司报到。秦师傅看了一眼儿子。你追问是哪个办公室，到门口找谁。代表压低声音，又换了套说法。你等记录员把他头一句话写全，才松开捏着渡单的手。'],
          ],
          proceed: {
            label: ['Enter the signed manifest and the exchange in the minutes', '把签名渡单和当场问答一并记入会议记录'],
            consequence: ['Qin and the other volunteers can cite the public record in later claims.', '秦师傅和其他自愿作证的人日后可以援引这份公开记录。'],
          },
          decisionLead: ['Qin’s son came over when the clerk read the entry back. The port had put his next shift down in pencil. He wanted his father to hear that from him. Qin asked the clerk for a numbered copy of the exchange, and his son wrote down the union steward’s name. “We’ll take it in together,” he said. He waited while his father checked the door number on the copy.', '记录员把刚写下的话念了一遍，秦师傅的儿子走了过来。码头把他的下一班用铅笔填在表上，他想亲口告诉父亲。秦师傅向记录员要了份带编号的副本，儿子记下工会联络员的名字。“咱俩一块儿拿过去。”他说完，等父亲把副本上的门牌又核了一遍。'],
          aftermath: ['The solicitor received the signed manifest. Qin and his son took the numbered copy of the exchange to the union in the biscuit tin. At the next shift the steward went with his son to check the rota. He came out with a copy of his hours and his name still on the board.', '律师收到了签名渡单。秦师傅和儿子把带编号的问答记录装进饼干盒，一起送到工会。下一班开工前，工会联络员陪儿子去查了轮班表。儿子拿到一份自己的工时记录，公告栏上的名字也还在。'],
          outcomes: [
            [
              ['Once the trial crossing was running, the two banks gave Qin a place on the passenger rota. The other signatories had nominated him after seeing whose trips he had recorded beside his own.', '试航开起来后，两岸居民让秦师傅参加乘客排班。那几位签名的人看见他在自家那一趟旁边还记了谁的行程，便推举了他。'],
              ['He took the first Sunday slot and missed his usual market. The next week a woman on his list brought her basket to the landing and laid out the greens she had chosen for him.', '他先认下周日那一班，错过了平时去的集市。下个星期，名单上一位妇人提着篮子来到渡口，摆开替他挑的青菜。'],
            ],
            [
              ['When the monitor tested the new ramp, Qin brought two other passengers who had signed the manifest. One could get aboard with a stick but needed a rail to come back down. The monitor put the return journey on the inspection sheet.', '监督员试验新坡板时，秦师傅带来了另外两位在渡单上签过名的乘客。其中一位拄拐能上船，下船却得有扶手。监督员把下船也列进了检查表。'],
              ['Qin’s wife chose the height of the temporary rail. On the way home she made him fold the ramp he had bought and carry it under his arm. She wanted both hands free to turn her own wheels.', '临时扶手装多高，是秦师傅的妻子定的。回家时，她让他把买来的坡板折好夹在腋下。她要腾出两只手，自己转轮椅。'],
            ],
            [
              ['After the move, Qin used the names on his copy of the signed manifest to invite the former passengers to a meeting at the estate. They found that boxes from two households had been delivered to flats with the same number in different buildings.', '搬家后，秦师傅按自己那份签名渡单上的名字，请旧日同船的人到小区碰面。大家一对，发现有两户的箱子送到了别栋楼的同号房。'],
              ['He borrowed a handcart and made the exchanges himself. A woman whose sewing machine had spent a week across the estate shortened his wife’s new curtains while he returned the cart.', '他借了辆手推车，亲自把东西换了回来。一位妇人的缝纫机在小区另一头放了一个星期，趁他去还车，她替他妻子把新窗帘改短了。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Have Wen Lu attest to the crossing and seal the passenger list', '由闻芦公证渡单，把乘客名单封存'],
            consequence: ['A second verifier must corroborate the journey. The council will hear questions through the ferryman.', '还须请另一名见证人独立核验，由闻芦代乘客接受质询。'],
          },
          hearing: [
            ['Su and an accountant counted the sealed manifest separately. When the port representative demanded that the passengers come forward, Wen Lu put his duty card on the table. “Start with the man who signed for the sandbags.” He pressed the old crease in the receipt flat with his thumbnail. “I can tell you what I carried. I can also tell you why I collected the money.”', '苏婶和会计分别清点了要封存的渡单。港务代表要求乘客上前，闻芦把值班证搁在桌上。“先问签过沙袋账的人吧。”他用拇指甲把收款凭证上那道旧折痕压平。“船上载了什么，我能说。钱为什么收，我也能说。”'],
            ['You could hear the clerk uncap the pen reserved for the vote. The accountant was still checking the last ticket against the ledger. Su turned the envelope so its blank flap faced him. He signed first, she signed beneath him, and you carried it to the table while the clerk was calling for the doors to close.', '你听见记录员拔开了准备用来记表决结果的笔帽。会计还在查最后一张船票能不能和船账对上。苏婶把信封转过去，没签字的封口朝着他。会计先签，苏婶签在下面。记录员开始叫人关门时，你才把信封送到桌前。'],
          ],
          proceed: {
            label: ['Submit the two verifications with the list still sealed', '提交两份核验，把乘客名单封存'],
            consequence: ['The crossing goes into the record while each passenger controls disclosure of their own entry.', '渡运经过进入会议记录，每位乘客仍可自行决定是否公开自己的那一条。'],
          },
          decisionLead: ['Qin’s wife asked how she could claim for the ferry fare if her name stayed in the envelope. The accountant wrote a claim reference on the back of her ticket and offered to verify her passage at the claims desk. She put the ticket inside her glove. “You can do that for me,” she said, and asked for another reference so her husband could make up his own mind.', '秦师傅的妻子问，名字还封在信封里，渡费怎么申报。会计在她的船票背面写了个索赔编号，说可以到理赔窗口替她核验乘船记录。她把票塞进手套。“我这份就托你了。”她又要了一个编号，让丈夫自己拿主意。'],
          aftermath: ['The manifest stayed with Su. When a reporter asked who had been aboard, Wen Lu sat down with her and opened his sandbag ledger instead. In the cabinet each passenger’s page had its own release slip, to be signed whenever that passenger was ready.', '渡单留在苏婶手里。记者来问船上载了谁，闻芦请她坐下，当着她的面翻开了自己的沙袋账。柜里每一位乘客的那一页都附有一张解封单，等本人愿意时再签。'],
          outcomes: [
            [
              ['The people running the landing needed to know how much weight to allow for mobility equipment. Wen Lu used the crossings he had verified to give them a working figure, and kept the names in Su’s cabinet out of the discussion.', '管渡口的人需要知道该为助行器具预留多少载重。闻芦用核实过的航次给了他们一个可用的数，苏婶柜里的名字没有带到会上。'],
              ['He spent two evenings weighing chairs with their owners beside him. One owner brought an empty shopping basket, then went home to fill it. She wanted him to use the weight she actually took on a Tuesday.', '他花了两个傍晚，请轮椅的主人到场，一起过秤。有位乘客拿来的是空菜篮，又回家把它装满。她要称的是她星期二出门时实际带的分量。'],
            ],
            [
              ['The concession’s claims officer asked Wen Lu for permission to match the sealed list against the contractor’s files. He sent her back to Su to request each release in person. Qin’s wife allowed a match for her crossing alone.', '承包方的理赔员问闻芦，能否把封存名单拿去和公司档案比对。闻芦请她去找苏婶，逐一向本人征求同意。秦师傅的妻子只准核对自己那一趟。'],
              ['A neighbour took longer to decide. Wen Lu met her after his paid shift and read the form aloud over a bowl of noodles. She asked him to bring an extra copy so she could mark up one and keep the other clean.', '一位邻居多想了些日子。闻芦下了有薪的班，约她吃面，把表念给她听。她请他再带一份，好在一份上做记号，另一份留干净。'],
            ],
            [
              ['The relocation clerk accepted Wen Lu’s attestation as evidence that the boat had served the vacated landing. A passenger could then bring a release slip to show that she had used it. One woman came in with the slip folded so that only the clerk could see the writing.', '迁居办事员采信闻芦的证明，确认那条船曾在已腾空的渡口载客。乘客可以再凭解封单证明自己从那里上过船。有位妇人把单子折起来带到柜台，只让办事员看见上面的字。'],
              ['She was given a slot to collect her new keys during Wen Lu’s last delivery round. He carried her boxes up in two trips. She had already put his name on the list of people the estate caretaker could let in.', '她领新钥匙的时间正赶上闻芦最后一轮送东西。他跑了两趟，把她的箱子搬上楼。她早已跟小区管理员打过招呼，闻芦来了可以放行。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Retrieve the control cabinet records with Cen', '陪阿岑取回控制箱记录'],
        consequence: ['Establish the sequence of the release and learn what the people on duty did that night.', '查清开闸的先后，也查清当班人那一夜做过什么。'],
      },
      chapter: {
        title: ['Three Minutes Slow', '备用表走慢三分'],
        text: [
          ['Cen wound up a lamp and set it on the gatehouse sill. She had been Liang Song’s first apprentice. Since his stroke she had read him one page of the duty log each evening. Sometimes he knocked twice on his bed with his good hand. She had learned that he meant read it again, even when the page held nothing but the weather and a list of worn bolts.', '阿岑给发条灯上了弦，搁在闸房的窗台上。她是梁松收的第一个徒弟。师父中风后，她每天晚上给他读一页值班日志。有时他会用能动的那只手在床板上敲两下。她知道那是要再读一遍，哪怕整页只记了天气和几颗磨损的螺栓。'],
          ['Mud had gathered in the cable trenches where the outside wall had shifted. You checked the rooms against the inspection sheet and sent everyone above ground. Cen opened the spare cabinet and lifted out a strip of machine print. Ink had bled round a rivet, but the first command was legible. Someone had authorised the opening. Liang’s notebook supplied the interval the machine could not explain. He had held the gate for three minutes waiting for the dispatch desk, then signed the clearance under repeated pressure from his supervisor.', '外墙错了位，泥浆积进了线槽。你对着检查单逐间核过，引大家到地面等候。阿岑打开备用柜，抽出一截机器记录。墨迹沿铆钉晕开，第一条指令还认得出：有人批准了开闸。机器记录说不清那段空档，梁松的工作本补了上来。他扣住闸门等了三分钟，想听调度台回话，主管接连催促，最后他签了许可。'],
          ['Cen sat on the doorstep with the book beneath her coat. At sixteen she had broken a gauge. Liang made her write down exactly where she had dropped it and then walked her to the storeroom to find a replacement. “I can read his signature out tonight,” she said. You held the light while she drew the notebook out again. “Or we can let the archivists hold this and begin with what the machine can verify. He’ll have a chance to read the transcript himself.” A drop ran down the sleeve of her coat. She moved the book before she wiped it away.', '阿岑把本子揣进大衣，坐在门槛上。十六岁那年她摔坏一块量表，梁松让她把失手的地方写得清清楚楚，然后领她去库房找替换件。“今晚我能把他的签名念出来。”她说。你举稳灯，她又把本子拿了出来。“也能先交给档案员保全，由机器能核实的事说起。让他自己也有机会看看笔录。”一滴水顺着她的袖子滑下来。她先挪开本子，才抹去水珠。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Submit the machine record beside Liang Song’s signed notebook', '并报机器记录与梁松签过的工作本'],
            consequence: ['The council can check the orders immediately. Liang will face scrutiny before the absent official who pressed him to act.', '议事会能当场核对催令，梁松也会先于缺席的催办人受到质询。'],
          },
          hearing: [
            ['Cen drew parallel lines on a borrowed whiteboard, one for each clock. The port representative seized on the three-minute discrepancy until Su sent him to the daily report. The discrepancy had been logged at noon. Cen drew in the offset. With the times aligned, everyone could see where Liang’s three minutes had gone.', '阿岑借来白板，画出两条平行线，分别对应两只钟。港务代表揪住相差的三分钟，苏婶请他去翻日报。正午对表时，这个误差就登记过。阿岑把时差标上。两个时间一对齐，大家才看清梁松争取来的三分钟用在了哪里。'],
            ['Cen read the authorisation number in the notebook, then the office named on the instruction to expedite. The reporters crowded around her before she had finished. She took three copies of the instruction out of her card case. “Here’s the column with his signature,” she said, tapping the notebook. She kept a finger over the second column until the nearest reporter picked up a copy. “Will you put this one next to it?”', '阿岑念出工作本里的许可号，又念了催办单上的签发岗。话还没完，记者就围了上来。她从名片夹里抽出三份催办单。“他的签名在这一栏。”她点了点工作本，又按着另一栏，等离得最近的记者拿起一份单子。“这栏也能一起登吗？”'],
          ],
          proceed: {
            label: ['File the authorisation and the order together', '把开闸许可和催办单并案提交'],
            consequence: ['The signed notebook and the pressure from above now have adjacent entries in the public record.', '签过字的工作本与上级催令在公开记录里并列可查。'],
          },
          decisionLead: ['The clerk wrote down Liang’s authorisation number and began to turn the page. Cen asked for a second entry, this time for the instruction from his supervisor. “If they want him to answer,” she said, “when do they want the other signature in the room?” The clerk drew a line below the entry for Liang and started a second one. Cen waited until he had written the office in full.', '记录员写下梁松签过的许可编号，正要翻页。阿岑请他再记一条，把主管的催令也写进去。“要他来作答，那另一个签字的人什么时候到场？”记录员在梁松那条下面划了道线，另起一行。阿岑等他把签发部门的全名写完。'],
          resolution: {
            index: 1,
            choice: {
              label: ['Accept the fixed term and put both orders before the independent inquiry', '接受限期承包，把两份签令交独立调查核查'],
              consequence: ['The port helps fund repairs and keeps a hand in scheduling. The inquiry follows the opening order up to the office that pressed Liang to sign.', '港务出资修闸，仍参与排定通航班次。调查会顺着开闸许可查到催梁松签字的部门。'],
            },
          },
          aftermath: ['Cen clipped both columns from the paper and read them by Liang’s bed. At the familiar two knocks she returned to the sentence with his signature. He let her finish it, then moved one knuckle across the newsprint to the name beside his.', '阿岑把见报的两栏剪下来，在梁松床边念给他听。熟悉的两下敲击声响起，她回去重读他签名的那一句。他等她念完，把指节沿着报纸挪到旁边的名字上。'],
          outcomes: [
            [
              ['When the residents drafted a rule for conflicting orders, Cen laid the signed notebook open so they could see which instructions Liang had received before he cleared the gate. They gave either person on duty the authority to halt an opening for review.', '居民拟定如何处理相互矛盾的指令时，阿岑摊开签过字的本子，让大家看清梁松签许可前收过哪些指令。大家定下共同值班的两个人中，谁都可以先叫停开闸，等核查完再说。'],
              ['At the next practice the younger keyholder called a halt before Cen had finished speaking. She wrote the time of his call down and handed him the book to complete the entry.', '下次演练，阿岑话还没说完，年轻的钥匙保管员就叫了停。她记下他喊停的时间，把本子交给他把那一条写完。'],
            ],
            [
              ['The monitor brought Cen a draft training sheet that quoted Liang’s signature line alone. Cen laid the filed order beside it, and the monitor asked her to write an exercise that began at the supervisor’s desk.', '监督员给阿岑看培训材料初稿，上面单引了梁松签字的那一行。阿岑把一并归档的催令放到旁边，监督员便请她从主管下令那一刻起编一道演练题。'],
              ['Cen gave the first exercise to the new manager. He called her after his shift to ask what he was meant to do when nobody picked up. She told him to bring the form he actually used, and they filled it in together.', '第一道题，阿岑交给了新经理。经理下班后打来电话，问一直没人接听该怎么办。她让他把平时真用的表带过来，两人一起填了一遍。'],
            ],
            [
              ['The authority that would run flood storage used the two filed orders in its handover. It asked Cen to show the incoming crew how a direction from the office had reached the machine seven years earlier. She took Liang’s signed notebook up to the library, where they could spread out the old wiring diagram.', '接管蓄洪的单位把两份归档的签令用进了交接，来请阿岑讲讲七年前办公室的指令是怎样传到机器上的。她把梁松签过字的本子带上坡，图书室有地方摊开旧接线图。'],
              ['She had intended to leave after an hour. The youngest worker stayed to trace a line that had disappeared under a fold. Cen helped her find both ends and missed the last bus down.', '她原本打算讲一个钟头就走。年纪最小的工人留下来，要查一条被折痕截断的线。阿岑陪她找到两头，错过了下坡的末班车。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Submit the machine record and entrust the notebook to independent archivists', '提交机器记录，把原本交第三方保全'],
            consequence: ['Liang can review the transcript. Other documents will have to establish where the pressure came from.', '梁松可以先看笔录，催令的来源需由别的文件证明。'],
          },
          hearing: [
            ['Cen drew the two clocks on the whiteboard. The port representative pointed to the three minutes between them. Su opened the noon report on the table, holding the corner down with a cup. The offset was written in the margin. While Cen corrected the timeline, two archivists slid Liang’s notebook into a numbered sleeve and signed across the seal.', '阿岑把两只钟画在白板上。港务代表指着中间差出的三分钟。苏婶在桌上摊开正午的日报，用杯子压住一角。时差就记在页边。阿岑校正时间轴时，两名档案员把梁松的工作本放进有编号的封套，在封口处签了字。'],
            ['Su handed you the dispatch call log. You added three incoming calls from the supervising office to the same timeline. The solicitor ran his finger from the last call to the printed authorisation and said he had enough to open a case. Cen asked him when the transcript would reach Liang. They agreed on a visit after his next rehabilitation appointment, when he could sit up long enough to annotate it.', '苏婶递来调度台的通话日志。你把主管岗位三次打来的电话标在同一条线上。律师的手指从最后一通电话划到机器打出的许可，说这些足够先立案。阿岑问笔录什么时候能送到梁松手里。他们约在他下次做完康复之后上门，那时他能坐起来，慢慢给笔录加注。'],
          ],
          proceed: {
            label: ['File the corrected chronology and the dispatch call log', '提交校正后的时序和调度通话日志'],
            consequence: ['The inquiry can start while the sealed notebook remains in independent custody.', '调查可以先行，工作本继续由独立机构封存。'],
          },
          decisionLead: ['The clerk asked whether he could print the relevant notebook page with the repair proposal. Cen pointed to the number on the archivists’ receipt. She wrote it beside the three calls on the whiteboard so the clerk could refer to the sealed book. “Send him that proposal too,” she told the solicitor. “He knows which houses they’ll have to call before they open the gate.”', '记录员问，能不能把工作本相关那一页印到修闸提案里。阿岑指了指档案员回执上的编号，把它抄到白板上的三通电话旁，方便记录员日后调阅封存的本子。“提案也给他送一份吧。”她对律师说，“开闸前该给哪几户打电话，他知道。”'],
          aftermath: ['At rehabilitation Liang dictated a phrase the supervisor had used on the telephone. Cen waited while he worked through the words one by one. The archivist copied them onto the transcript and wrote the notebook’s custody number beside his annotation.', '做完康复，梁松口述了主管在电话里讲过的一句话。阿岑等着他一个字一个字说完。档案员把原话补进笔录，在那条批注旁写下工作本的封存编号。'],
          outcomes: [
            [
              ['Cen brought the corrected chronology to a community drill. A keyholder who could reach the far bank only by walking to the road asked to hear the dispatch calls at their original intervals. He heard his own chance to get a word in come and go.', '阿岑把校正后的时序带到河湾共管的演练上。一位钥匙保管员要走到公路上才能联系对岸，请大家照原来的间隔把调度电话报一遍。轮到他有机会插话时，他听着那几秒就这么过去了。'],
              ['He recorded a short call that the next person on duty could practise before leaving home. Cen went round to listen on his kitchen phone. The first thing he wanted to know was whether she could hear him with the tap running.', '他录了一段简短的通话，供下一位轮值的人出门前练习。阿岑去他家用厨房的电话试听。他先问的是，水龙头开着还能不能听清。'],
            ],
            [
              ['A concession clerk entered the notebook’s custody number in a register of sources for the inquiry finding. Cen used that number to arrange for Liang to see the lines the finding cited, with an archivist there to turn the pages.', '承包方的办事员把工作本的封存编号登记到调查结论的来源簿里。阿岑凭这个编号约了查阅，让梁松自己看看结论引的是哪几行，由档案员在旁帮他翻页。'],
              ['Liang asked for the form to dispute the amount taken from his supplement. Cen carried it to rehabilitation for him to fill in after his exercises. He left a space for the dates and asked her to check those against the transcript.', '梁松要了一张表，想对补贴扣减的数额提出异议。阿岑把表带到康复室，等他练完再填。他把日期那一栏空着，请她对着笔录核准。'],
            ],
            [
              ['When the gatehouse closed, the archivist gave Cen a copy of the corrected chronology for the library. Liang asked for the recorded calls to be included. The librarian set up a listening station where the old operators could come by after moving day.', '闸房关门后，档案员给了阿岑一份校正过的时序，供图书室收藏。梁松请他把通话录音也放进去。管理员摆了张试听桌，方便老闸工搬完家后来听。'],
              ['One of them recognised the voice of a dispatcher he had lost touch with. Cen helped him find a new address, then went back to the estate drains while the two men sat down to write to each other.', '有个老闸工听出了多年没联系的调度员的声音。阿岑帮他找到了新地址，便回迁居点接着铺雨水渠。两位老人各自坐下，给对方写起信来。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Check the provisional school register with An Qing', '与安晴核对借读班名册'],
        consequence: ['Recover missing addresses from the alleys. Families must trust you with what their forms contain.', '从街巷补齐住址，你也得让家长放心把申请资料交给你。'],
      },
      chapter: {
        title: ['Which Name at Roll Call?', '点名时用什么姓'],
        text: [
          ['An Qing had given the classroom to people waiting out the warning. In the corridor she knelt over exercise books spread out to dry. On the wall were two marks from when you had stood back to back to see who was taller. Yours had your childhood nickname beside it. The next girl had written only her grandmother’s surname. An Qing put a box of chalk in your hand. “Parents and children first. Then we’ll talk about who lived where.”', '安晴把教室腾给等警报过去的人，自己蹲在走廊里，把练习簿一摊摊晾开。墙上还有两道记号，是你们背靠背比个头那次画的。你那道旁边写着小名，隔壁一个女孩只写了祖母的姓。安晴递给你一盒粉笔。“先把家长和孩子点齐。再谈谁住在哪儿。”'],
          ['A grandmother arriving for her grandson brought two bags of flour and a bundle of applications from seven years ago. Teachers used to write down the parents’ shifts when a family could not produce proof of residence. That way they knew where to find someone if a child fell ill. “A man came for copies after the flood,” the grandmother said. “My grandson’s name made it into the caption under a relief photograph. We waited in that house all winter for an inspector.” She set the flour down and straightened one of the pages with the side of her hand.', '一位祖母来接孙子，提了两袋面粉，还带来一叠七年前的借读申请。有的家庭拿不出居住证明，老师就把家长的班次写上，孩子生病时好去找人。“洪水过后有人来要复印件。”祖母说，“我孙子的名字上了救助活动的照片说明。我们在那间屋里等了一个冬天，没等到查灾情的人。”她放下面粉，用手掌侧边拂平一页纸。'],
          ['You laid out the old house numbers in order. Four dead-end lanes fell entirely inside a parcel designated for storage. Volunteers used your drawing to find three families who had missed the evacuation call, making a second trip for the one furthest in. Once everyone was uphill, An Qing covered the numbers with her sleeve. Adults could identify their own homes in public, she said, or a land registrar could verify the addresses privately. The grandmother offered to sign for her own door. “Ask him about his name when he’s old enough to answer you.”', '你按老巷的门牌顺序把申请摊开。四条断头巷全被划进了标作仓储用地的地块。志愿者照着图找见三户没接到撤离电话的人家，最里面那户又跑了一趟才接出来。等人都上了坡，安晴用袖子盖住门牌。她说，可以请成年人公开指认自己的住址，也可以交地籍员私下核实。祖母愿意为自家门牌签名。“他的名字，等他大到能自己答话，你们再来问他。”'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Invite consenting adults to mark their own addresses', '请同意露面的成年人标注自己的住址'],
            consequence: ['Households can cite the public map in individual appeals. Landlords may use the same addresses to make inquiries.', '各户可以用公开地图申诉，房东也可能循着住址来核查。'],
          },
          hearing: [
            ['An Qing turned the cadastral map so the doors faced the audience. Somebody in the third row recognised the rear window of the third building and pointed out the alley beyond it. A locked warehouse entrance was enough for the patrol to report the entire parcel vacant. Nobody had gone round to the other door.', '安晴转了半圈地籍图，让图上的门朝着会场。第三排有人认出了沿街第三栋的后窗，顺手指给大家看窗后的窄巷。巡查的人看见仓库正门锁着，就把整块地报成无人居住，没绕到另一扇门去看。'],
            ['The grandmother walked up with a folded umbrella for a stick. She pointed to her own room. “The back door catches your heel. Here. If you measure from the front you’ll miss it.” The surveyor bent sideways to follow the umbrella tip. An Qing took her arm on the way down, then handed the clerk a clean map with the consenting adults’ marks and no children’s names.', '祖母拄着折伞走上台，只指了自己那间。“后门夹鞋跟，就这儿。你要从正门量，可就量漏了。”测绘员弯过身去看伞尖指着哪儿。下台时安晴扶了祖母一把，又交给记录员一份干净的图，上面只有同意公开的成年人自己做的标记，没有孩子的名字。'],
          ],
          proceed: {
            label: ['File the adult annotations on the public map', '将成年人自愿标注的住址列入公开地图'],
            consequence: ['A family that marked its door has a reference for its appeal.', '标过自家门牌的人，可以在申诉时引用地图。'],
          },
          decisionLead: ['A reporter reached for the grandmother’s umbrella to hold it while he photographed her mark. She let him hold it and kept her hand over the marks next to hers. “These doors are theirs to show you,” she said. An Qing handed the clerk a second map for the repair plans, with the passage behind the warehouses drawn wide enough for the barrier crew to see where they had to go.', '记者想拍下祖母画的记号，伸手替她拿伞。她把伞交给他，一只手还盖着旁边几户的记号。“那些门得问人家愿不愿意给你看。”安晴给记录员另递了一张施工用的图。仓房背后的通道画得宽些，装挡水板的人一看就知道从哪儿走。'],
          aftermath: ['The adults who had volunteered their addresses walked the old lanes with the land registrar. When a landlord asked who had lived behind one of the doors, the registrar referred him to the public map and shut the folder of school forms. The grandmother lent the exhibition room the threshold that used to catch her heel and proofread the label herself. It stopped at her name.', '自愿公开住址的大人陪地籍员重走了旧巷。一个房东问某扇门后都住过谁，地籍员请他去看公开的图，把装学校申请表的夹子合了起来。祖母把夹过鞋跟的门槛借给展室，自己校了一遍展签。上面写到她的名字就停了。'],
          outcomes: [
            [
              ['An Qing used the public map to ask the gate committee for a warning point at the uphill end of the lanes. Three adults who had marked their doors showed where sound from the old bell used to die behind the mill wall.', '安晴拿着公开地图去找闸务委员会，请他们在巷子靠坡的那头设一个警报点。三位标过自家门牌的居民指给大家看，旧铃的声音传到磨坊墙后哪里就听不见了。'],
              ['They lent a back step for the first sound test. An Qing sent the children to read inside while the adults stood in the rain and called out which signal they could hear.', '第一次试铃，有一户人家借出了后门台阶。安晴让孩子们进屋读书，大人站在雨里，听清哪一声就报出来。'],
            ],
            [
              ['The surveyor pinned the grandmother’s public annotation beside a damage estimate that stopped at the front doorway. She used her mark to show him the shared stairs, where salt had reached the first landing. He took another measurement for the compensation file.', '测绘员把祖母公开标过的图钉在一份损失估算旁，那份估算只算到前门。她沿着自己的记号指给他看共用楼梯，盐水曾经漫到第一处平台。他为理赔档案重新量了一遍。'],
              ['She asked the attic tenant to be there when he returned. They spent an evening sorting out which repairs they had each paid for. The tenant found a receipt she had used as a bookmark.', '测绘员再来时，她请阁楼的房客也到场。两个人花了一个晚上理清各自出过哪些修理费。房客找出一张原先夹在书里当书签的收据。'],
            ],
            [
              ['An Qing asked the adults with public annotations to identify the lane junctions in the children’s drawings. The grandmother found an old step mislabelled as the end of the lane. She could put a finger on her own doorway and show how much further it went.', '安晴请公开标过住址的大人帮孩子认画上的巷口。祖母发现有级旧台阶被写成了巷尾。她按住自家门的位置，给孩子比画还要往里走多远。'],
              ['The children asked her to walk that distance with them on the new estate. They ran out of pavement by the bicycle shed. She waited while they paced it back the other way and wrote the extra steps in the margin.', '孩子们请她到新小区陪他们走同样远。走到车棚边，人行道就没了。她等着他们掉头再走，把余下的步数写在纸边。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Give the numbers to the registrar and show only the occupied area', '密交门牌给地籍员，对外只画范围'],
            consequence: ['The published map protects families’ privacy. Each household will still have to submit its own claim.', '公开地图保住借读家庭的隐私，逐户补偿仍需分别申报。'],
          },
          hearing: [
            ['An Qing rotated the map to show the alleys behind the warehouses. The registrar watched someone in the audience trace the path from a rear window to the last door. When it was time to verify the numbers, he and An Qing sat apart from the meeting and went through the forms, one by one. His signed finding established that seventy-three households had occupied the area.', '安晴把地图转了个方向，露出仓房背后的窄巷。地籍员看着台下有人从一扇后窗一路划到巷子尽头那扇门。核实门牌时，他和安晴坐到离会场稍远的地方，把申请一份一份看完。他签字确认，那片地方当年住过七十三户人家。'],
            ['A council member asked to attach the school register. An Qing stopped at the end of the row to give a parent a blank claim form. Then she gave one to the person waiting behind him. “Could you show me which regulation requires the children’s names?” she asked, turning back at last. The clerk entered the registrar’s finding while the council member looked through his papers.', '有位议事会成员提出把借读名册附上。安晴走到一排椅子尽头，先递给一位家长空白申报表，又给等在他身后的人递了一张。这才回过身问：“能指给我看看，哪条规定要求查孩子的姓名吗？”那人低头翻文件，记录员先把地籍员的结论记了进去。'],
          ],
          proceed: {
            label: ['File the verified area map without identifying families', '提交经核验的街巷范围图，隐去各户身份'],
            consequence: ['The council must reckon with the occupied lanes. Individual files can be opened at the families’ request.', '议事会须承认这些街巷住过人，各家的资料由本人申请后再启用。'],
          },
          decisionLead: ['The registrar asked how to get notices to families who had already moved. An Qing fetched envelopes from the school and wrote the claims office’s return address on the first one. The grandmother asked for one herself. She wanted to see whether the surveyor would visit the back entrance if she asked him in her own name.', '地籍员问，已经搬走的人该去哪里收通知。安晴去学校拿来一叠信封，先在第一封上写好理赔办公室的回信地址。祖母也要了一封。她想亲自署名问问测绘员，能不能请他从后门走一趟。'],
          aftermath: ['The anonymous map went up in the claims office. After school An Qing set aside two hours for parents who wanted to file an individual claim. Their children waited at the next table, drawing on exercise paper ruled in large squares.', '隐去姓名的图挂进了办事处。安晴放学后留出两小时，给想单独申报的家长填表。孩子们就在旁边一张桌上等着，用大格练习纸画画。'],
          outcomes: [
            [
              ['The gate committee drew its first evacuation sectors from the verified area map. An Qing saw that the school’s temporary classroom lay across a sector boundary from the assembly point. She asked both sector wardens to join a practice walk.', '闸务委员会照核验过的范围图划出第一批撤离片区。安晴看出，学校的临时教室和集合点隔着一条分界线。她请两个片区的负责人都来走一遍。'],
              ['One lived too far away to reach the school at short notice. An Qing gave the practice whistle to the caretaker, who went out after lunch to see where it could be heard above the mill.', '其中一位住得远，接到通知也赶不及到校。安晴把演练用的哨子交给门卫。午饭后门卫出去试了试，看站在哪里吹才盖得过磨坊的响声。'],
            ],
            [
              ['A family from the storage parcel asked An Qing for help with a late compensation claim. The registrar matched their door to the verified area in a closed appointment. An Qing waited outside until they came out with the address confirmed.', '仓储地块内有户人家过了申报期，来找安晴帮忙理赔。地籍员单独约见他们，对照核验过的范围查了门牌。安晴在外头等着，直到他们拿着住址核验证明出来。'],
              ['The father had lost half a shift coming to the appointment. He asked the claims office for a time after six for the next family. An Qing heard him make the request and added the office number to the notices she sent home.', '父亲为了赴约少上了半个班，便问理赔窗口能不能给下一户安排六点以后的时间。安晴听见了，把办事处的电话加进发给各家的通知里。'],
            ],
            [
              ['A family still waiting for a permanent flat turned up at the wrong school. With their permission, the registrar confirmed their former lane privately, and An Qing used the confirmation to keep the siblings together on provisional places until the move was settled.', '一户还在等正式住房的人家跑错了学校。经他们同意，地籍员私下核实了原来住的巷子。安晴凭核实结果给兄妹俩都留了借读名额，让他们在住房定下来前能待在同一所学校。'],
              ['The older child brought a dictionary back to the reading table on her last Saturday. She asked to borrow it for another week. An Qing wrote the return date down and asked which school she ought to send the next book to.', '姐姐最后一个星期六来读书桌时带回了一本字典，又问能不能再借一周。安晴写下归还日期，问下一本书该寄到哪所学校。'],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ['Help Dr. Luo transfer the patients under observation', '和罗医生转运留观病人'],
        consequence: ['Recover the first emergency records. Patient permission determines what can be released.', '查找七年前最早的一批急诊记录，能使用哪些内容由患者授权决定。'],
      },
      chapter: {
        title: ['The First Clean Cup', '第一只干净的杯子'],
        text: [
          ['Dr. Luo read the serial numbers off the oxygen cylinders and you tied markers round the necks of the full ones. A man on a bed recognised the old sleeve guards in your bag. Seven years ago he had swallowed salt water getting through the narrow door behind the warehouses. Your mother had handed him the first clean cup he could drink from. “He was my first admission that night,” Luo said. She found the entry and set it beside the clearance form. He had reached the clinic seven minutes after the area had been declared empty.', '罗医生念出氧气瓶上的编号，你在装满的那些瓶颈上系好记号。病床上有人认出了你包里的旧袖套。七年前，他从仓房后面的窄门挤出去，呛了几口海水。头一只可以喝水的干净杯子，是你母亲递给他的。“那晚收的第一个病人就是他。”罗医生翻出那条记录，搁在撤离单旁。按单子上的时间，低地已经报作无人，七分钟后他才到诊所。'],
          ['The clinic had moved three times. Luo took two stamped pages out of a carton of old charts. The first was the transfer receipt she had signed for seventeen files delivered to the port office. The second was the incident report stating that no records of injuries on shore had been received. Luo said the port had told her to name the patients in any appeal. She had asked for the files back and kept both stamped pages when the request went unanswered. On the bed the man folded his blanket again, getting the corners even.', '诊所搬过三次。罗医生从一箱旧病历里取出两张盖了章的纸。第一张是她签过的移交回执，十七份病历送到了港务办公室。第二张是出险报告，上面写着没有收到岸上伤者的资料。罗医生说，港务方让她申诉时把病人的姓名都报上去。她要求退还病历，没有收到回音，就把两张盖章的纸都留了下来。床上的男人又折了一遍毯子，把几个角理齐。'],
          ['When the ambulance came, the man asked you to read the consent form out loud. He would release the time of admission. He wanted to keep his medical history, his employer’s name and his daughter’s address to himself. You read the narrower authorisation back to him before he signed. Luo could seek that kind of specific permission from the patients she could still reach, or ask independent reviewers to verify an anonymous chronology. Several former patients had died. She set their files back in the carton and looked for the permissions they had already left.', '救护车到了，男人请你把授权书念一遍。他愿意公开就诊时间。至于病情、原单位，还有女儿的住处，他想留给自己。你把缩小了范围的授权内容重念给他听，他才签字。罗医生可以向还联系得到的人逐一征求这样的授权，也可以请独立核验人查证不记姓名的时序。有几个病人已经去世。她把他们的病历放回纸箱，去找他们生前留下的授权。'],
        ],
      },
      approaches: [
        {
          choice: {
            label: ['Ask willing patients to authorise release of their admission times', '请愿作证的患者授权披露就诊时间'],
            consequence: ['Testimony supplies directly verifiable times. The patients who consent will have to face questions.', '就诊时间可逐条直接核验，愿意公开的患者也要面对追问。'],
          },
          hearing: [
            ['Luo read the places in the sequence people had arrived: the warehouse door, the stone bridge, the ferry landing. The old incident map showed flooding in a neat band along the sea wall. She put the first three locations on it. Together they traced the low road behind the warehouses straight into the occupied lanes.', '罗医生照伤者送来的先后念出地点：仓房后门、石桥、渡口。旧出险图上的水患是沿海堤涂得整整齐齐的一条阴影。她把最早的三个地点标上去，连起来正是仓房背后那条低路，直通住人的巷子。'],
            ['The first patient gave his admission time by telephone. When he had answered the clerk, he asked his daughter if he could hang up. They had agreed to eat at half past five. Luo waited through the small click at the other end, then turned over the transfer receipt to show her signature. “I can stay,” she said. “Start with who received these.”', '第一位病人在电话里报了就诊时间。答完记录员的问题，他问女儿可不可以先挂，两人约好五点半吃饭。罗医生等到那头轻轻咔哒一声，才把移交回执翻过来，露出自己的签名。“我还可以留一会儿。”她说，“先查当时是谁收的。”'],
          ],
          proceed: {
            label: ['File the authorised testimony and trace the transfer receipt', '提交获授权证词，追查移交回执'],
            consequence: ['Individual times are on record within the scope of consent. The inquiry can follow the documents to their recipient.', '经本人授权的就诊时间进入记录，调查可以顺着文件追查收件人。'],
          },
          decisionLead: ['Luo asked to see the clerk’s copy of the call. Beside the admission time he had left space for the patient’s employer. She laid the consent form over the blank and asked him to draw a line through it. Then she put her own old staff number beside the transfer receipt. If the receiving office had questions about the delivery, she would take them at the clinic in the morning.', '罗医生请记录员给她看看电话笔录。接诊时间旁还留着一栏，要填病人的雇主。她把同意书盖在空格上，请记录员划掉那一栏，又在交接回执旁补上自己当年的工号。收件部门要问那批材料怎么送的，明早到诊所找她就行。'],
          aftermath: ['The first patient received a slip confirming his statement. He copied the clinic’s appointment number on the back. “I’m bringing my daughter in when I get my glasses,” he told Luo. He was tired of making her read both sides of every menu. Next time he wanted to order for her.', '第一位病人收到一张证词核验通过的便笺，在背面抄了诊所的预约号。“配眼镜的时候我把女儿带上。”他告诉罗医生。每次吃饭都要女儿替他把菜单正反面念一遍，他想下次也替女儿点一次菜。'],
          outcomes: [
            [
              ['At the clinic uphill, the first patient asked Luo to show the gate committee his authorised admission time when it drew up emergency transport instructions. He came along to explain what the walk from the warehouse door had felt like with water in his lungs.', '到了坡上的诊所，第一位病人请罗医生在闸务委员会拟定急救转运办法时，拿出他授权公开的就诊时间。他也去了，讲自己肺里呛了水，从仓房那道门走出来是什么滋味。'],
              ['The committee asked him to try the stretcher route during a drill. At a sharp turn he asked to get down and watch the volunteers take it empty. They moved a pot off the wall before they tried again.', '委员会请他在演练时试试担架走的路。到一个急弯，他请人放他下来，想看看志愿者抬着空担架怎么过。再试之前，大家先把墙头一只花盆移开。'],
            ],
            [
              ['The first patient took his statement to a compensation appointment. The time Luo had permission to disclose was enough for the monitor to check his presence after clearance. The clerk crossed out the request for his daughter’s address.', '第一位病人带着证词去办理赔。罗医生获准公开的时间，足够监督员核实清场后他还在那里。办事员划掉了要求填他女儿住址的那一栏。'],
              ['He asked Luo to read the offer aloud. He used some of the payment to replace a set of tools he had left downstairs. When his daughter asked what he would mend first, he held out the loose handle of her saucepan.', '他请罗医生把赔付通知念给他听，拿出一部分钱，补买了原来留在楼下的一套工具。女儿问他打算先修什么，他递过她那只柄松了的奶锅。'],
            ],
            [
              ['At the new hospital the first patient asked Luo to place the authorised statement in his own hand before she sent his referral. He wanted to keep the account of the flood with his personal papers. He checked that the referral gave the new doctor the history needed for his care.', '到了新医院，第一位病人请罗医生先把获准公开的证词交到他本人手里，再发转诊单。他想把洪水那一段经过留在自己的文件里。他也核对了转诊单，确认新医生看病所需的病史都写在上面。'],
              ['His daughter spent her lunch break finding a folder with a pocket for each. At the next visit he took out the referral himself while she was still locking her bicycle.', '女儿用午休时间找来一个有两个夹层的文件夹。下次看诊，她还在锁自行车，他已经自己把转诊单取了出来。'],
            ],
          ],
        },
        {
          choice: {
            label: ['Submit an anonymous timeline verified by independent reviewers', '由医师和独立核验人递交匿名时序'],
            consequence: ['The public can examine times and totals. The transfer receipt must establish responsibility separately.', '公众可以查验时间和人数，问责仍要单独核对移交回执。'],
          },
          hearing: [
            ['Luo marked the warehouse door, stone bridge and ferry landing in order of admission. The pencil line followed the low road into the lanes. Two reviewers signed at the foot of the chronology, certifying that the first four emergency cases had arrived after the official declaration that the area was empty.', '罗医生按接诊先后标出仓房后门、石桥和渡口。铅笔线沿着低路进了巷子。两名核验人在时序表末尾签字，证实最早四次抢救都发生在官方宣布撤离完成以后。'],
            ['Somebody called out for the patients’ names. Luo turned the transfer receipt over so her own name faced up. “You can ask what I did,” she said. “My patients have their lives to get back to.” The room went quiet enough for her to hear the clerk drag the receipt across the table. She gave him a moment to find the stamp before she read out the receiving office.', '有人在台下喊着要病人的名单。罗医生翻过回执，把自己的名字朝上。“我做过什么，你们可以问我。”她说，“病人还要过自己的日子。”会场安静下来，她听见记录员把回执拖过桌面的声音。她等他找到印章的位置，才念出收件部门。'],
          ],
          proceed: {
            label: ['File the certified counts, locations and transfer receipt', '提交经核验的人数、地点和移交回执'],
            consequence: ['The inquiry can challenge the evacuation timeline and track the missing files. The charts the reviewers checked stay at the clinic.', '调查可以重核撤离时序，追查失踪文件。供核验用的病历仍由诊所保管。'],
          },
          decisionLead: ['The treasurer started to pass Luo the estimates for replacing the clinic. She pointed to the admissions marked after midnight, then asked whether the figures included a way to get those patients uphill. A volunteer tore a blank strip off the bottom of the sheet. Luo asked her to write the stops where a van could turn. She kept the slip beside the certified totals for the vote.', '管账的人刚要把新诊所的估价单递给罗医生，她就指了指午夜过后的几条接诊记录，问估价里算没算怎么把这样的病人送上坡。志愿者从纸底下撕了一条空白。罗医生请她写下哪些站点能让诊车掉头，把纸条和核实过的人数放在一起，等着表决。'],
          aftermath: ['The anonymous timeline entered the inquiry. The reviewers returned every chart they had checked to the clinic. At follow-up appointments Luo explained who could inspect each document. Some patients signed where she pointed. Others folded the consent form and took it home to read at their own table.', '匿名时序进入调查，核验员把查过的病历逐份交还诊所。后来病人来复诊，罗医生逐一解释每份材料可以给谁看。有人照她指的地方签了字，也有人把授权书折起来，带回家放在自己桌上慢慢看。'],
          outcomes: [
            [
              ['Luo used the verified case locations to show the community committee which lanes were furthest from the clinic. The committee agreed to lend the clinic a room near the landing once a week for collecting repeat medicines.', '罗医生用核实过的病例所在位置，给河湾委员会看哪几条巷子离诊所最远。委员会答应每周借渡口旁的一间屋，供病人领取续开的药。'],
              ['She took the first shift herself and brought a box of envelopes large enough to hide the labels. By closing time the ferryman who had unlocked the room was sitting outside with her, working out where to put a shelf.', '头一班她亲自值，带来一盒足够遮住药签的信封。快关门时，来开门的船工坐在外头和她商量架子装在哪儿。'],
            ],
            [
              ['The monitor used the certified counts to check a compensation summary. A whole set of patients had disappeared from a subtotal because the opening date on the form was later than the first admissions. Luo brought the reviewers back to confirm the correction.', '监督员用经核验的人数复核赔款汇总，发现表上的起算日期晚于最早的几次入诊，有一批病人因此没算进小计。罗医生又请核验员来确认更正。'],
              ['She spent a morning with the receiving clerk preparing notices the clinic could give to patients whose claims needed checking again. They spent longest deciding how to get word to one man who came in only when his nephew could drive.', '她和收件员花了一上午备好通知，由诊所转交给申报需要复核的病人。最费工夫的是商量怎么把话带给一位老人，他只有侄子能开车送他时才来。'],
            ],
            [
              ['The new hospital asked Luo how many fittings the patients from the low ground would need for respiratory equipment. She gave its stores team the reviewers’ verified count and checked equipment sizes separately with the patients she still saw.', '新医院问罗医生，低地迁来的病人用呼吸设备一共需要多少配件。她把核验员确认的人数交给库房，再和仍在她这儿就诊的人逐一核对配件尺寸。'],
              ['A patient who relied on the winter van discovered his mask would fit the new supply. Luo showed him where to pick it up after the fuel money expired. He practised the walk from the bus stop with her, pausing halfway to see whether the bench was dry.', '一位靠冬季接送车来复诊的病人发现，自己的面罩能接到新配件上。罗医生指给他看油费补贴用完后该去哪儿领。他跟她从公交站试走一遍，半路停下来看长凳干了没有。'],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ['Who Will Testify?', '谁来作证'],
  decision: {
    title: ['The Last Train', '最后一班车'],
    text: [
      ['At dusk the clerk took the old clearance form out of the proposal and clipped your submission to the front. Someone wanted a corrected register before the vote. The clerk pointed to the clock. Acknowledging that the clearance was unreliable would let the urgent plan go through. Reconciling all seventy-three households with the claims register would take months. Outside, a volunteer held the station door with her foot while two people carried a bench uphill.', '黄昏时，记录员抽出提案里的旧撤离单，把你递交的材料夹在最前面。有人提出，先把名册改好再表决。记录员指了指钟。议事会现在确认撤离单不可靠，应急方案就能先走。七十三户要一一补进理赔名册，得花几个月。门外，一位志愿者用脚抵住站门，让两个搬长凳的人先上坡。'],
      ['The council’s treasurer wrote three figures for the money available. One funded repairs if the river bend took over the gate. One came with a three-year concession and a compensation clause that outside supervisors could enforce. The third paid towards relocation uphill and let the low streets take flood water. An old man at the back asked whether the third figure covered the loss of a workshop. The treasurer left his question beside the figure and passed the sheet round.', '管账的人写出三个数。河湾接管旧闸，能拿一笔修缮费。签三年承包合同，能拿另一笔，赔付条款由独立监督员督促履行。第三笔用来补助居民往高处搬，低处街巷用作蓄洪。后排有位老人问，第三个数算不算失掉一间修理铺的钱。管账的人把问题记在数字边，让那张纸传下去。'],
      ['You reached for the brass key and felt the ridge where the thread had been wound. “She always wanted the names put back,” you said. Su looked down at the marks left by the bench legs on the station floor. “She’d have wanted to hear what those people have to say about where they live next.” The platform bell rang once. You set the key down within reach of both of you and moved your chair in to vote.', '你摸出黄铜钥匙，摸到缠过线的那道凸棱。“她一直想把名字补回去。”你说。苏婶低头看着候车厅地板上长凳腿留下的印子。“他们以后住哪儿，她也想听听他们自己怎么说。”站台铃响了一下。你把钥匙放在两人都够得着的地方，把椅子往桌边拉了拉，等着表决。'],
    ],
  },
  resolutions: [
    {
      label: ['Put the old gate under shared community management', '把旧闸交给河湾共管'],
      consequence: ['Residents gain the authority to halt the gate. Repairs take priority in the public budget and the town shuttle must wait.', '居民拥有停闸权，公用经费先供闸房，市区接驳车要等。'],
    },
    {
      label: ['Accept a fixed-term concession with independent oversight and compensation', '接受固定期承包，附独立监督与赔付条款'],
      consequence: ['The operator finances immediate repairs. The port retains a share of scheduling authority for the duration of the agreement.', '承包方立即出资修缮，合同期内河湾仍须让渡一部分调度权。'],
    },
    {
      label: ['Withdraw from the low ground and redirect funds to relocation', '退出低地，把建设款转为搬迁补助'],
      consequence: ['Compensation and safer housing take priority. That money will go only so far in replacing work and neighbourhood ties.', '优先赔付并迁往高地，补助很难填平沿河生计和街坊关系的损失。'],
    },
  ],
  endings: [
    [
      {
        title: ['Two Rings at the Landing', '渡口的两次铃'],
        text: [
          ['In March the river bend spent its winter money on the old boat and the gatehouse. The town shuttle was deferred another quarter. Wen Lu hung the running costs beside the schedule and gave the two banks turns at setting departure times. The first resident on duty rang the stop bell when the waves came up. A man walking to the early shift wanted to know which of them meant to tell his foreman. Wen Lu sat beside him on the slope and asked him for the number.', '三月，河湾拿过冬经费修好了旧船和闸房。市区接驳车又推迟了一个季度。闻芦把账贴在时刻表旁，让两岸住户轮流排班。头一位轮值的人见浪起来，拉了停闸铃。赶早班的人问，他们谁打算跟自己的工头说。闻芦在坡上坐到他身旁，问工头的电话号码。'],
          ['With help from the union, Qin’s son put in a claim for back pay using his own shift records. While he waited for a ruling, he took turns collecting his father’s medicine and helping Wen Lu plan the new ferry stops. Together they used up a whole notebook on households the old map had put under a single parcel number. “Write the landing they actually use,” Wen Lu told him. The young man ruled another column.', '在工会的帮助下，秦师傅的儿子凭自己的轮班记录递了追薪申请。等裁决那阵子，他有时给父亲取药，有时帮闻芦安排渡船停靠的地方。旧图把那些人家都算在同一块地里，两人却记了满满一本。“写他们现在在哪个渡口上船。”闻芦说。年轻人又划出一栏。'],
          ['Su brought breakfast on the first trial crossing. Wen Lu rang once for the passengers to sit, then again for the person counting on shore. You could smell warm rice through the cloth on the bowl. Wen Lu kept his hand on the mooring rope until an answering bell came across the water.', '头一回试航，苏婶带着早饭上了船。闻芦摇一下铃，让船里的人坐稳，又摇一下，叫岸上负责点数的人回声。隔着盖碗的布，你已经闻见热米饭的香气。闻芦的手一直搭在缆绳上，等到水那头传来应答才放开。'],
        ],
      },
      {
        title: ['A Stretch of Hired Water', '租下的一段水路'],
        text: [
          ['The contractor put in new pilings before spring and kept the guaranteed public crossings. Wen Lu signed for three years as captain. For the first time he could hand the boat over and get a tooth looked at. Every day for two hours the freight movements sent the passenger boat round the long way. He posted the actual delays outside the school, where the independent monitor could copy them on her walk home.', '承包方赶在开春前换了护桩，合同规定的公益渡船也照常开。闻芦签了三年船长合同，头一回能把船交给别人，自己去看看牙。每天货船进出的两个钟头，客船要绕远路。他把实耽误了多少分钟贴在校门外，独立监督员回家经过时就能抄下来。'],
          ['Qin’s wife took her old ferry ticket to the claims desk to verify the crossing for her own application. Qin bought a folding ramp with the first payment. He wanted access put in the contract. In the office the manager asked how often a ramp wore out. Qin unfolded his in the doorway. “I can show you how often she needs it,” he said. His wife waited until the manager had moved his chair before she let Qin take her through.', '秦师傅的妻子带着旧船票到理赔窗口，给自己的申请补上乘船凭证。秦师傅拿第一笔赔款买了块折叠坡板，想让合同把上下船的无障碍通道写清楚。经理问坡板多久会用坏，他索性当着经理的面在门口展开。“我给你看看她一天要用几回。”他妻子等经理挪开椅子，才让他推自己进去。'],
          ['You helped add replacement costs to the application and returned the brass key to Su. On your way back, a child was explaining the bright mark on a new piling to somebody waiting for the ferry. He pointed out where the water stood that afternoon. From the bank you could read it for yourself.', '你帮他们把更换费用写进申请，又把黄铜钥匙还给苏婶。回来的路上，一个小孩正对等船的人讲新护桩上那道醒目的线，指给他看当天下午水到哪里。站在岸边，你自己也看得清楚。'],
        ],
      },
      {
        title: ['Wen Lu’s Last Ticket', '闻芦的最后一张船票'],
        text: [
          ['On the last moving day Wen Lu carried boxes and Qin’s wife’s reclining chair to the resettlement estate. The old banks were being given over to flood storage. His wooden ferry would become a shelter and several benches. His grandson helped unload the chair. “I could still teach you how to use the pole,” Wen Lu said. They both looked down at the trailer where the boat lay, high enough for a man to walk under.', '最后一个搬家日，闻芦把箱子和秦师傅妻子的躺椅运到迁居点。旧河岸划作蓄洪地，那条木船要拆成一座棚亭和几张长凳。外孙帮他卸躺椅。“撑船的事，我还可以教你。”闻芦说。两人一起朝拖车看过去，船架在那里，高得够人从底下走过。'],
          ['Qin’s relocation allowance covered the new flat. The form had nowhere to put how many children Wen Lu had taught to swim. You helped him sort tickets by season. He chose one for Qin’s wife and stamped it ARRIVED. She made a final trip to the landing in her wheelchair. From the flat she could see the clinic roof, she told you. It took longer than she expected to learn which pavement she could use all the way there.', '搬迁补助够秦师傅一家安下新房。表上没有一栏能写闻芦教会过多少孩子游水。你帮他把船票按季节分好。他给秦师傅妻子挑了一张，盖上“已到”。她坐着轮椅最后去了一趟渡口。她告诉你，从新房已经看得见诊所的屋顶，想走到那儿，得花比想象中更久的工夫去认哪条人行道一路都能走通。'],
          ['The uphill shuttle stopped at the last building. At the station Wen Lu took the ticket clip out of his pocket. His grandson had driven that afternoon and was still sitting with both hands on the wheel. Wen Lu waited for him to take one hand off. “For your timetable,” he said, putting the clip into his palm.', '上坡的班车在最后一栋楼前停了停。到了车站，闻芦才从口袋里掏出票夹。外孙开了一下午车，两只手还搭在方向盘上。闻芦等他腾出一只手，把票夹放进他掌心。“给你夹时刻表。”他说。'],
        ],
      },
    ],
    [
      {
        title: ['A Key for Two People', '两个人的钥匙'],
        text: [
          ['The community spent the road money on a gauge, new lights and a line to the far bank. Cen handed over authority to two people on each shift, one from a household on the old flood channel. When a keyholder came late the first month, workers on the early shift walked half a mile across wet planks. At the quarterly meeting he brought his own incident report. The woman who chaired the meeting made room on the table for it and asked him how far he had to come from work. They moved the changeover twenty minutes.', '河湾把原先铺路的钱用来买水尺、装新灯、接对岸的传声线路。阿岑把调度权交给每班两人，其中一户得住在旧洪道边。头一个月，有一回拿钥匙的人迟到了，早班工人踩着湿木板绕了半里地。季度会上，他带来自己写的失误报告。主持的人在桌上给它腾出地方，问他下班赶来有多远。他们把交接时间挪了二十分钟。'],
          ['On his first walk outside Liang went straight to the gatehouse. On the whiteboard he wrote WAIT FOR AN ANSWER FROM THE FAR BANK. It took him most of a cup of tea. Cen showed him the same instruction in the new operating book, then found him a chair by the window. When they were both awake in the night he told her what he had expected to hear on the telephone seven years before. She listened until the stove settled.', '梁松头一回出门散步，径直走到了闸房。他在白板上写“先等对岸回话”，写了将近一盏茶的工夫。阿岑翻给他看新操作簿里的同一句话，又在窗边给他找了把椅子。半夜两人都醒着，他说起七年前等电话时，原以为那头会说什么。她听着，听到炉火渐渐安静下来。'],
          ['Before the changeover Cen asked you to try the new speaking tube. Someone answered across the water. Cen asked them to repeat the last house number. Liang kept a palm over his cup to hold in the heat. Only when the number came back did he close the window.', '换班前，阿岑让你试试新的传声筒。对岸回了一声，她又请人复述最后一户门牌。梁松用手捂着杯口保温，等那个数字清楚地传回来，才关窗。'],
        ],
      },
      {
        title: ['At the End of the Term', '到期复议'],
        text: [
          ['The concession paid for new parts before the spring surge. For the first time there was electric light across the gatehouse roof. Cen stayed on as a mechanic. She could stop the gate in an emergency and the port set the shipping schedule. When the new manager asked why she had logged one delay in three places, she took him outside and showed him where a resident’s doorstep stood relative to the gauge in the empty lot. He added a space on the form for the name of anyone still nearby.', '承包款赶在春汛前付清了新闸件。旧闸房屋顶第一次亮起电灯。阿岑留在维护岗位，紧急时能停闸，通航班次由港务方排。新经理问为什么一次延迟要记三遍，她带他出了门，叫他比一比住户的门槛和荒地水尺各有多高。回来后，他在表上加了一栏，记附近还有谁。'],
          ['Two months later, the inquiry confirmed that the order to expedite had bypassed the dispatcher. Both the order and Liang’s signed authorisation appeared in its findings. Compensation began under the agreement and Liang lost part of his retirement supplement over the authorisation. Cen still picked him up for rehabilitation every week. Once the driver had to come back to the door. They were arguing over where he should put the north arrow on a sketch of the day room.', '两个月后，调查确认当年的催令绕过了调度。调查结论同时列出催令和梁松签的开闸许可。赔付按合同启动，梁松也因签过许可失去一部分退休补贴。阿岑还是每周接他去做康复。有一次司机都返回门口来叫了，两个人还在争，活动室草图上朝北的箭头该画在哪里。'],
          ['You last visited the gatehouse on a day bright enough to leave the lights off. On the wall calendar a black circle marked the Monday when the term expired. Cen was tightening a screw in the chair for public observers. “Sit in it,” she told you. “Tell me if you can see the papers from there.”', '最后一次去闸房那天，天亮得没必要开灯。墙上的台历用黑圈圈出了合同到期的那个星期一。阿岑正在拧紧公众旁听席的椅子上一颗螺丝。“坐上去试试，”她对你说，“看看从那儿能不能看清文件。”'],
        ],
      },
      {
        title: ['The Clock Comes Down', '退下来的钟'],
        text: [
          ['Once the low ground was vacated, the gate was used for flood storage. Cen took a crew uphill to lay drains at the resettlement estate, through the winter she had set aside for opening a repair shop. Liang went to the gatehouse once more to check a dimension he thought he had written down backwards. Cen waited for him to finish, then lifted the slow clock off its hook.', '河湾退出低地后，旧闸只管蓄洪。阿岑领一队人给坡上的迁居点接雨水渠，用掉了她本来留给开修理铺的那段冬闲。梁松最后去了一次闸房，查工作本上有个尺寸是不是写反了。阿岑等他查完，才把那只走得慢的钟从钩子上取下来。'],
          ['She brought it to the new library. The librarian asked if she meant to set it right. Cen fetched a screwdriver and took the back off. Beside the slot in the spring housing stood two little figures she had scratched there at sixteen, waiting for Liang to finish his noodles. She held the cover steady while he felt the scratches. Then she closed it and set the hands to the right time.', '她把钟送到新图书室。管理员问她打不打算把钟调准。阿岑找来螺丝刀，卸了背盖。发条槽旁站着两个小人，是她十六岁那年等梁松吃完面时刻的。她扶稳背盖，让梁松摸了一会儿那几道刻痕。再装回去，她把指针拨准了。'],
          ['They used the library for evening classes in spring. Liang showed the children how to measure the slope from the new bus stop. When all the chairs had filled, Cen propped the door open a shoulder’s width. She stayed by the board, listening to neighbours on the street calling to one another on their way home.', '开春以后，图书室用来办夜校。梁松教孩子怎么量新车站那边的坡。椅子都坐满后，阿岑把门撑开一肩宽。她留在黑板边，听得见街上邻居回家时互相招呼。'],
        ],
      },
    ],
    [
      {
        title: ['A New Column by the Names', '名单旁边的新一栏'],
        text: [
          ['The school moved halfway up the hill. Gatehouse repairs left enough for two classrooms, and gym lessons meant walking to the mill’s drying yard. The station waiting room was set aside for families waiting on the delayed shuttle. While she and the children painted a wet-weather diversion on the corner, An Qing persuaded the shift rota to include one resident each week to walk with the class.', '小学搬到了坡腰。修过闸房，经费只够两间教室，上体育课得走到磨坊晒场。车站候车厅腾出来给等延后开通的接驳车的家庭。安晴带着孩子在路口画雨天绕行的路线，一边说动轮值会每周派个住户，陪老师领孩子走这一趟。'],
          ['At the first gate budget meeting the grandmother brought a tenant from an attic room. She wanted to know from what day a lease counted. Halfway through the question she recognised it as the one she had asked when she applied for a school place. The chair looked down at the rota. Someone fetched a ruler, and by the end of the evening there was a column for temporary residents to take a shift, using their actual addresses.', '第一次开闸务预算会，祖母带了个住阁楼的房客。她问租约从哪一天起才算数。问到一半，她认出来，这正是自己从前申请借读时讲的话。主持的人低头看了看轮值簿。有人去取尺，散会前簿上添了一栏，临时住户也可以用实际住址报名轮值。'],
          ['You helped An Qing hang a height chart on the new wall. She marked each space with the date and left the heading blank. Two new children came in that afternoon on provisional places. She let them choose the names they wanted on the chart, then gave each a pencil and waited for them to find their own height.', '你帮安晴把身高表贴到新墙上。她在每一格旁记下日期，表头留着空。下午来了两个新借读的孩子。她让他们自己选要写上去的名字，各给一支笔，等他们找到自己那道高度。'],
        ],
      },
      {
        title: ['The Address Behind the Stamp', '公章背后的地址'],
        text: [
          ['The concession paid for the school’s move and scheduled the first freight passage of the day before lessons. An Qing took late slips to the oversight board until it agreed to try an extra vehicle on wet mornings. As the students settled into the new timetable, their parents were still running for the earliest factory bus. She carried their application in the same folder the following week.', '承包合同给学校出了一笔搬迁费，也把头一趟货班排在上课前。安晴一周一周地带迟到记录去监事会，终于争取到雨天试行加一辆小车。孩子们慢慢习惯了新课表，家长们还在跑着赶最早的厂车。下个星期，她把他们的申请也装进了同一个文件夹。'],
          ['The grandmother put her compensation notice back in its envelope before she opened the door to the surveyor. She showed him where a neighbour used to put a pot on the sill each summer. The sound meant there was enough for anyone to have some. He put a tick beside OCCUPANCY VERIFIED. She held her pen above the next box, the one about ownership. “That’s for the other office,” he said. She wrote the two findings on separate lines and took her time signing.', '开门见测绘员之前，祖母先把赔付通知装回信封。她指给他看，夏天邻居总把锅搁在哪处窗台。哪家听见锅一响，就知道有饭可分。测绘员在“居住情况已核实”旁打了勾。她的笔悬在下一栏上，那一栏问房屋归谁。“这要找另一个办公室。”他说。她把两件事分两行写下来，最后签名签得很慢。'],
          ['A donor plaque went up by the school entrance. Across from it, in the front of the gatekeeper’s book, An Qing tucked the oversight board’s address. After class a child copied it onto her grandmother’s palm. “Wait till we get home before you wash it,” she said, holding on to the hand a little longer.', '校门口挂起了捐助牌。安晴在对面门卫值班簿的首页夹进一张纸，写着监督委员会的地址。下课后，有个孩子把地址抄到祖母手心。“回到家再洗手。”她说完，又多牵了一会儿。'],
        ],
      },
      {
        title: ['The Turn They No Longer Take', '那条已经不用绕的路'],
        text: [
          ['Once the relocation payments cleared, An Qing delivered school admission slips to seven temporary addresses in one afternoon. Families had moved to three estates, and friends who used to walk home together had been assigned to two schools. She tried setting up a Saturday reading table. The first week only the grandmother came, carrying enough boiled eggs to feed twelve children. An Qing put a saucepan on for tea and they ate two eggs apiece.', '搬迁款拨下来以后，安晴一下午跑了七处临时住址，把入学回执交到人手里。新家分在三个小区，原来一道放学回家的伙伴进了两所学校。她试着办了张周六读书桌。第一周只来了祖母一个，带的煮蛋够十二个孩子吃。安晴架了小锅烧水泡茶，两人各吃了两个蛋。'],
          ['The seats filled over the following weeks. Children drew routes they would never have to walk again. Some made the roads wide enough for processions. Others needed space at each corner for the name of the person who had sold something there. An Qing brought older residents in to help check the drawings. One day the children would look down at the flooded land and be able to say which street was under it.', '往后几周，桌边慢慢坐满了。孩子们画那些再也走不着的回家路。有人把路画得宽宽的，像能过一整支队伍；有人坚持在每个拐角留出空，写过去是谁在那儿卖什么。安晴请老人来一起校对。以后孩子们低头看见蓄洪地的水，也能说出底下是哪条街。'],
          ['After a spring shower you carried the first bundle of drawings to the library. The grandmother’s grandson showed you the newly paved way back. An Qing stopped where habit told her there ought to be a turning. The boy ran ahead a little, saw her standing there and came back for her hand.', '一场春雨过后，你们把头一叠画送进图书室。回去时，祖母的孙子给你们指了刚铺好的直路。安晴走到习惯里该拐弯的地方，还是站住了。孩子往前跑了一小段，看见她还留在那儿，又跑回来牵她的手。'],
        ],
      },
    ],
    [
      {
        title: ['The Light at the Top of the Hill', '坡顶还有一盏灯'],
        text: [
          ['Once the river bend took over the gate, it lent the clinic an empty house uphill. At first the generator had to go down to the works by day and come back to run the oxygen equipment at night. At the first budget meeting Luo wrote down how often it had been needed and invited the people with chronic conditions to do the arithmetic with her. One woman brought the notebook in which she logged her daughter’s treatments. The clinic kept the generator. The gate crew put off a piece of work on the ferry to pay for a second one.', '河湾接管旧闸后，把坡上的空房借给了诊所。起初发电机白天抬去工地，夜里还得抬回来供制氧设备。头一回开预算会，罗医生写下它用过多少次，请有慢性病的住户到桌前一起算。一位母亲带来了记女儿每次治疗的本子。发电机留给诊所，闸房那头把一项修船活往后挪，腾钱再买一台。'],
          ['Once the inquiry was under way, someone at the clinic spent part of every day helping patients file claims. Luo had dreaded hearing what her old patients thought of her. The first complaint was about the wait. The second was about the chairs. She went to the station with a volunteer for a bench, and somebody behind her called out that there was a pharmacy receipt she could help with once her hands were free.', '独立调查启动后，诊所每天要抽人帮患者申报。罗医生一直怕听见老患者怎么说她。先有人嫌等得太久，接着有人嫌椅子太少。她和志愿者去车站搬长凳，听见背后有人喊，等她腾出手，帮忙看看一张药店收条。'],
          ['Early one evening in March you and Su fastened the last window of the old clinic. From there you could see the light in the new building, though it was too far to make out faces. The first person up the hill held the glass door until the next one had reached it.', '三月初的一个傍晚，你和苏婶扣上旧诊所最后一扇窗。隔着坡路，望得见新诊所的灯，已经认不清灯下人的脸。第一个走上坡的人拉住玻璃门，等后面的人走到。'],
        ],
      },
      {
        title: ['A Key to a Different Drawer', '一副另开抽屉的钥匙'],
        text: [
          ['The contractor paid for a medical transport van and asked for disaster patients’ files to cost the insurance. Luo put the reimbursement figures in one drawer and kept the medical charts in another, with a separate key cut in front of the monitor. Payments took another fortnight to clear. Until they came through, the clinic let several patients put their prescriptions on account.', '承包方出钱给诊所换了合规诊车，又要拿受灾病人的资料来核算保险费。罗医生把报销数字和病历分锁在两个抽屉里，当着监督员的面另配了一把钥匙。核账多花了半个月，等钱拨下来前，有几位病人的药钱先在诊所挂账。'],
          ['A former receiving clerk found the original transfer receipt. The papers had gone into municipal custody at his supervisor’s instruction and nobody had updated the port report. Luo waited while he wrote down the staff who had handled the boxes and the office that held them. Patients could ask that office for their own files. When the first payments arrived, Luo read an older man’s notice line by line. He heard that a borrowed cylinder could be reimbursed and went home to find the old one, though he had long since taken the valve off it.', '当年的收件员找到了原始交接回执。主管让他把材料转交市政档案，港务的出险报告后来没人补填。罗医生等他记下经手人的名字和文件移交的部门。病人可以去那个部门调自己的病历。第一批赔款下来，罗医生给一位老人逐行念通知。他听见借氧气瓶也能报，回家去找那只旧瓶，瓶嘴早就叫他拆下来了。'],
          ['The next time you visited, the van was going to the station for two people coming off a late shift. Luo left the key with the next doctor and looked over the transfer figures the new monitor had sent. On her way out she stopped and drew a red circle around a fare that had come in short.', '你下回来时，诊车要去车站接两个下晚班的人。罗医生把钥匙留给接班的医生，又看了一眼新监督员送来的转账细目。走到门口，她停下来，用红铅笔圈出一笔少算的车费。'],
        ],
      },
      {
        title: ['Everyone on the List', '候诊的人都到了'],
        text: [
          ['When the downstream clinic closed, Luo visited each patient still under observation to check who would renew their prescriptions. The new hospital was heated. Some of the older residents at the end of the lanes could not find their usual doctors in the new booking system. You put their stops back into the volunteer driver’s route. A payment from the old flood claim covered fuel for the wheelchair van for one winter. Luo wrote the month it ran out beside the new route.', '下游诊所关门那天，罗医生去每位留观病人的临时住处，确认接下来由谁给他们续开药。高处新院有暖气，巷尾几位老人却在新挂号系统里找不到熟悉的门诊。你把他们的停靠点一一加回志愿车的路线。一笔旧灾赔款够轮椅车烧一个冬天的油，罗医生在新路线旁记下了钱用完的月份。'],
          ['The last unopened box uphill held cups and saucers from the first room Luo had used as a clinic. The new waiting room cupboard was narrow. She kept the cups that nested and took the rest to the canteen for people between homes. Someone turned over an enamel cup and recognised the writing underneath. They called a friend over to settle which of them had borrowed it in the first week of the flood.', '最后搬上坡的那只纸箱一直没拆，里面是罗医生最早拿来当诊室的那间屋里留下的杯碟。新候诊室的柜子很窄，她把叠得起来的杯子留下，其余送进给搬家人过渡用的食堂。有人翻过一只搪瓷杯，认出底下的字，喊了朋友来，一定要弄清发水头一周究竟是谁借的那只。'],
          ['That evening the first spring tide collected on the flats below. The old clinic windows had been taken out ahead of it. From the hospital entrance Luo heard the driver call through the names on his route sheet. One of them went unanswered. He kept the doors open and called it again.', '那晚，坡下平地蓄起了第一场春潮。旧诊所的窗子赶在水来前卸走了。罗医生站在新院门口，听司机照着路线单挨个叫名字。有一个名字没人应。他开着车门，等了等，又叫一遍。'],
        ],
      },
    ],
  ],
} satisfies BookStory;

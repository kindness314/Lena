import type { BookStory } from "../book-story-types";
import openingExpansion from "./expansions/zk/1";
import briefingExpansion from "./expansions/zk/2";
import rehearsalExpansion from "./expansions/zk/3";
import audienceExpansion from "./expansions/zk/4";
import performanceExpansion from "./expansions/zk/5";
import endingExpansion from "./expansions/zk/6";

export default {
  title: ["Where the Moon Goes", "月亮去哪儿了"],
  expansion: [openingExpansion, briefingExpansion, rehearsalExpansion, audienceExpansion, performanceExpansion, endingExpansion],
  aftermathPosition: "after",
  opening: {
    title: ["A Moon in a Schoolbag", "书包里的月亮"],
    text: [
      ["Ning carried the moon to school in her schoolbag. It was round and white, with a long wooden handle that stuck out beside her water bottle. She and her grandmother had cut it from a box of breakfast cereal. The front was covered with white paper. On the back there was still a picture of a bowl of milk.", "宁宁把月亮装在书包里带到了学校。月亮又圆又白，长长的木把手从水壶旁伸出来。她和奶奶用装早餐麦片的纸盒剪出了它，正面贴着白纸，背面还印着一碗牛奶。"],
      ["Her little brother Bo followed her down the steps to the school yard. ‘I know my line,’ he said. ‘Has anybody seen the moon?’ He put his hands around his mouth, and the last word came out louder than Ning had ever heard it. A boy from her class turned around. Ning pulled Bo a little closer. ‘Save that voice. We need it at the end.’", "弟弟小博跟着她走下通往操场的台阶。‘我记得我的台词。’他说，‘有人看见月亮了吗？’他把双手拢在嘴边，最后两个字喊得特别响。宁宁班上有个男生回过头来。宁宁把小博拉近一点。‘把这个声音留着。演到最后，我们还要用呢。’"],
      ["They had planned to put on their shadow play in the yard that afternoon for Family Day. At lunch, rain filled the yard. By the last bell there was water under the legs of every chair. Through the glass doors Ning watched Ms. Qian turn the sign for the show around so that its white back faced the school gate. Bo saw it too. His mouth moved once. Then he pulled up the hood of his coat.", "他们本来打算下午在操场上为家庭日演一场皮影戏。午饭时，下起大雨。放学铃响时，每把椅子都泡在水里。隔着玻璃门，宁宁看见钱老师把演出牌转了过去，空白的背面朝着校门。小博也看见了。他动了动嘴，拉起了外套的帽子。"],
    ],
  },
  openingChoice: {
    label: ["Ask about the empty hall", "问问能不能用空着的礼堂"],
    consequence: ["Ning takes Bo inside to find Ms. Qian.", "宁宁带着小博进楼找钱老师。"],
  },
  briefing: {
    title: ["Until Five", "五点之前"],
    text: [
      ["Ms. Qian was standing in the hall, drying her glasses on the edge of her shirt. The hall was warm, and the rain sounded much farther away in there. She listened without interrupting. Then she pointed at the wall clock. ‘The music class needs this room at five. You can have it until then. You can use the small screen from the reading corner. I can bring a lamp.’", "钱老师站在礼堂里，用衬衣下摆擦眼镜。礼堂很暖和，雨声听起来也远了许多。她一声不响地听完，指了指墙上的钟。‘五点音乐课要用这里。五点以前，你们可以用。阅读角那块小幕布也可以拿来。我去找盏灯。’"],
      ["Ning found Jia, who played the rabbit, and A-Min, who did the sound with a tin cup. They moved the chairs back from the door and set up the screen together. From the front row, Ning could see that Bo would have to stand to one side and speak across the hall. He had only tried it at Grandma's kitchen table. She caught herself telling him where to put his feet and stopped halfway through the sentence.", "宁宁找来了演兔子的佳佳和拿铁皮杯配音的阿敏。大家把椅子从门边挪开，一起支起幕布。宁宁坐到第一排，发现小博得站在一边，隔着大半间礼堂说话。他只在奶奶家的饭桌边练过。她刚想告诉他脚要站在哪里，话说到一半又咽了回去。"],
      ["‘It takes four of us to move all this,’ Jia said, when Ning picked up two wet chairs at once. ‘There are four of us.’ She took one chair out of Ning's hands. They had time to get the room ready and try out one part of the show before the people outside came in. At the door, a small child kept jumping to see through the glass.", "看见宁宁一下提起两把湿椅子，佳佳伸过手来。‘这些东西要四个人搬。我们正好有四个人。’她从宁宁手里拿走一把椅子。等外面的人进门前，他们还有时间布置礼堂，再试演其中一段。门口有个小孩不停地往上蹦，想透过玻璃看看里面。"],
    ],
  },
  missions: [
    {
      choice: {
        label: ["Help Bo try his line", "陪小博试一句台词"],
        consequence: ["Ning lets Bo choose where he feels ready to speak.", "宁宁让小博自己选一个开口说话的地方。"],
      },
      chapter: {
        title: ["From the Last Row", "从最后一排听"],
        text: [
          ["Bo took his coat off and laid it along a chair as if someone were already sitting there. ‘I can say it in here,’ he told Ning. ‘I'll show you.’ He opened his mouth. From the hall next door came a loud laugh. Bo waited until it was gone. By then he was watching his shoes.", "小博脱下外套，平平地铺在椅子上，好像那儿已经坐了一个人。‘我在这里也能说。’他对宁宁说，‘说给你听。’他刚张开嘴，隔壁屋子就有人大笑起来。小博等笑声过去，眼睛已经看向了自己的鞋。"],
          ["Ning knew what she would usually say. Louder, Bo. She heard the words all the way down to the sharp sound at the end of his name, and kept them in her mouth. ‘Do you want me to stay here,’ she asked, ‘or go right to the back?’ He looked up at the rows they had just carried in. ‘Can we try both?’", "宁宁知道自己平时会说什么。小博，大点声。那句话已经到了嘴边，她甚至听见自己叫到他名字时扬起的声音，最后还是忍住了。‘你想让我留在这儿，’她问，‘还是走到最后一排？’他抬头看着他们刚摆好的几排椅子。‘能不能都试试？’"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Stay beside Bo for the first try", "第一次试演，站在小博身边"],
            consequence: ["They practise taking a breath together.", "他们练习一起吸一口气。"],
          },
          hearing: [
            ["Ning stood so close that the sides of their shoes touched. She took one slow breath. Bo copied her, and his shoulders came down from around his ears. ‘Has anybody seen the moon?’ The question was small, but all the words were there.", "宁宁站得很近，两人的鞋边碰在一起。她慢慢吸了一口气。小博跟着做，原本快耸到耳边的肩膀放了下来。‘有人看见月亮了吗？’声音很轻，几个字却一个也没丢。"],
            ["A-Min lifted his head from the next row. ‘I have. It's in a schoolbag.’ Bo laughed so hard that he had to take another breath. This time Ning waited to see when he took it.", "阿敏在旁边一排抬起头。‘我看见了。在书包里。’小博笑得又得吸一口气。这一回，宁宁等着看他什么时候吸气。"],
          ],
          proceed: {
            label: ["Let Bo take the next breath first", "下一次，让小博先吸气"],
            consequence: ["He chooses when to begin.", "他自己选什么时候开口。"],
          },
          decisionLead: ["Bo carried his coat over to a chair by the screen. Then he put up one hand. ‘If you see this, I'm still getting ready,’ he told Ning. She took a step back. Bo lowered his hand and took a breath, all on his own. From her new spot Ning heard the sleeve of his shirt brush the cloth.", "小博把外套拿到幕布边的一把椅子上，然后抬起一只手。‘你看见我这样，就是我还没准备好。’他对宁宁说。宁宁往后退了一步。小博放下手，自己吸了一口气。隔着这一步，宁宁听见他的袖子擦过幕布。"],
          aftermath: ["That night at the kitchen table, Bo wanted to tell the story again. He drew a breath so big his cheeks filled up. Ning waited with her piece of bread in the air. He let the breath go in a laugh, and she waited for the next one too.", "那天晚上在饭桌上，小博还想把故事讲一遍。他吸了好大一口气，腮帮子都鼓了起来。宁宁手里的面包举在半空，等着他。那口气化成一阵笑，她又等了他下一口气。"],
          outcomes: [
            [
              ["The next time the four friends played the whole story, Bo asked Ning to put her hands in her pockets for his part. ‘You can still breathe,’ he said. She was glad of that. Her pockets were full of bits of tape.", "四个伙伴下回从头演这出戏时，小博请宁宁在轮到他那一段时把手插进口袋。‘你还是可以吸气的。’他说。宁宁听了挺高兴。她的口袋里装满了碎胶带。"],
              ["Bo took so long to get ready that a bit of tape stuck to Ning's thumb. He finished his question while she was trying to pull it off. Then he asked if he could do the tree's part as well.", "小博准备了好一会儿，一小截胶带粘在了宁宁的大拇指上。她正想把它揭下来，他已经问完了那句话。接着他问，大树那一段能不能也让他演。"],
            ],
            [
              ["Bo asked Ning to help him make up another question for the child who had looked under the screen. They sat on the kitchen floor. When Bo put his hand up, Ning waited, just as she had when they tried his line together.", "小博请宁宁帮他再想一个问题，问那个往幕布底下找过的孩子。两人坐在厨房地板上。小博一抬手，宁宁就等着，跟两人一起试台词时一样。"],
              ["‘What would you keep on the moon?’ he said at last. Ning went to say ‘nothing’ and changed her mind. She drew a little garage with room for three cars. Bo put the picture in the box with the rabbit.", "‘你会把什么东西放在月亮上？’他终于开口。宁宁差点说‘什么也不放’，又改了主意。她画了个能停三辆小汽车的小车库。小博把画收进了装兔子的盒子。"],
            ],
            [
              ["When the girl who had borrowed his line saw Bo at school, she asked him how to stop running out of air. He stood beside her and took a slow breath. She tried it with him, then put up her hand so he would give her a little longer.", "借过小博台词的女孩在学校遇见他，问他怎么才能说到一半还有气。小博站在她身边，慢慢吸了一口。她跟着试了试，又抬起手，让他再多等一会儿。"],
              ["She had made up a part for the brother in the top bed and wanted Bo to read it. He had to ask her to slow down when she told him his words. She did, and he said the last two along with her.", "她给睡上铺的哥哥编了一段戏，想让小博来念。她告诉他台词时说得太快，他只好请她慢一点。她放慢了，最后两个字他跟她一起说了出来。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Listen from the back", "走到最后一排听"],
            consequence: ["Bo tries speaking to the person farthest away.", "小博试着对离他最远的人说话。"],
          },
          hearing: [
            ["At the back, Ning held up her hand and tried to look as though she was asking a question in class. Bo watched her for a moment. Then he looked right at her and said his line. She could hear the first part clearly. The last word was so soft that it could have been anything.", "宁宁走到最后一排，举起手，装成在课堂上要提问的样子。小博望了她一会儿，直直地看着她，把台词说了出来。前半句听得很清楚，最后两个字太轻了，什么都像。"],
            ["‘Has anybody seen the what?’ Ning called. Bo almost hid his face in his hands. Then he smiled and tried just the last word. It sounded like the shout he had given in the yard that morning. Two little faces came up against the glass. Bo waved at them before he looked back at Ning.", "‘有人看见什么了？’宁宁喊。小博差点用手把脸捂起来，接着一笑，单把最后两个字又说了一遍。声音像早上在操场上那一声喊。两张小脸贴上了玻璃。小博先朝他们挥挥手，才回头看宁宁。"],
          ],
          proceed: {
            label: ["Save a place in the back row", "在最后一排留个位子"],
            consequence: ["Bo knows where to look when he speaks.", "小博知道开口时该看哪里了。"],
          },
          decisionLead: ["Ning turned one chair in the last row a little toward the screen. ‘Can one of those two sit there?’ Bo asked. The children at the glass waved again, with their hands high above their heads. He waved back. Then he took his coat over to the screen so he could use both hands if he needed to point.", "宁宁把最后一排的一把椅子朝幕布转了一点。‘能让那两个小孩中的一个坐这儿吗？’小博问。贴着玻璃的孩子又挥起手，把手举得比头还高。小博也朝他们挥手，然后把外套拿到幕布边，这样要指给大家看的时候，两只手都空着。"],
          aftermath: ["Later, Bo asked Ning to stand out in the hall at home. He had a new line to try. She heard him clearly through the kitchen door. ‘Can I have the last piece of cake?’ Grandma answered from even farther away. ‘Half!’", "后来，小博请宁宁站到家里的过道上，说他有句新台词要试。隔着厨房门，她听得一清二楚。‘最后一块蛋糕能给我吗？’奶奶在更远的地方接话。‘分你一半！’"],
          outcomes: [
            [
              ["One of the children from the window told Bo she had heard him from the back row all the way to the end of his question. He asked which word had been clearest. ‘Moon,’ she said. ‘I was waiting for it.’", "先前贴在窗玻璃上的一个孩子告诉小博，她坐在最后一排，把他那句话从头到尾都听清了。他问哪个词最清楚。‘月亮。’她说，‘我就等着听这两个字。’"],
              ["On Monday she helped him try the whole story out in the yard. She walked to the wall each time he started a new part. By the time he got to the stream she had to turn sideways to hear past a football game.", "星期一，她陪小博在操场上把整出戏试了一遍。他每开始新的一段，她就往墙那边走。等他说到小溪那里，旁边已经踢起了球，她得侧过身才听得清。"],
            ],
            [
              ["Bo had looked right across the room when he asked his question, and the child in the saved seat had been waiting to answer. ‘I was going to say the roof,’ she told him. ‘Then that boy thought of the sofa.’ Bo asked her to show him the roof she meant.", "小博提问时朝礼堂最远处望去，坐在预留位子上的孩子正等着回答。‘我本来想说屋顶。’她告诉他，‘后来那个男孩想到了沙发。’小博请她指给他看，说的是哪个屋顶。"],
              ["It was the flat one over the bicycle shed. She drew it with two birds facing different ways. Bo borrowed her blue pencil and put the moon where both birds would have to turn to see it.", "是自行车棚那个平平的顶。她画了出来，还画了两只朝着不同方向的鸟。小博借了她的蓝铅笔，把月亮画在一个两只鸟都得转头才能看见的地方。"],
            ],
            [
              ["After the girl tried his line, Bo wondered whether other visitors wanted to know how far their voices went. At school he put a chair by one end of the hall and carried another as far as he could down the other end. Then he asked the girl to choose one.", "女孩试过他的台词以后，小博想，别的小观众会不会也想知道自己的声音能传多远。他在学校的走廊一头放了把椅子，又把另一把尽量往另一头搬，然后请女孩挑一把。"],
              ["She took the far chair and asked him to whisper. She missed every word. Bo walked two floor tiles nearer, and this time she heard enough to tell him where he could put the moon to bed.", "她挑了远的那把，请他小声说。她一个字也没听见。小博往前走了两块地砖。这回她听懂了一些，能告诉他可以把月亮放在哪儿睡觉。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Find out why the moon keeps falling", "看看月亮为什么老往下掉"],
        consequence: ["Ning checks the puppet Grandma made.", "宁宁检查奶奶做的月亮。"],
      },
      chapter: {
        title: ["A White Circle", "白纸片"],
        text: [
          ["Jia held the rabbit in front of the lamp. Ning raised the moon, and the rabbit jumped toward the round shadow. Something brushed Ning's sleeve. When she looked down, she was holding a bare stick. The moon had dropped behind the screen.", "佳佳在灯前举起兔子。宁宁举起月亮，兔子朝圆圆的影子跳过去。有什么东西擦过宁宁的袖子。她低头一看，手里只剩一根光秃秃的木棍。月亮掉到了幕布后面。"],
          ["She picked it up. The place where Grandma had fixed the handle felt soft. A little rain had got into the schoolbag. Ning tried to hold the circle by its edge. On the screen a shadow as big as a bunch of bananas rose out of the moon. Jia moved her rabbit away. ‘It's all right if we use your hand,’ she said. ‘What do you want it to do?’", "宁宁捡起月亮。奶奶固定把手的地方摸着发软。雨水渗进书包里了。宁宁试着捏住圆片的边。幕布上，月亮边冒出个像一串香蕉那么大的黑影。佳佳把兔子移开。‘你的手也能演。’她说，‘你想让它做什么？’"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Give the moon a stronger handle", "给月亮装个结实的把手"],
            consequence: ["Ning and Jia work on it together at the table.", "宁宁和佳佳到桌边一起修。"],
          },
          hearing: [
            ["Jia found a strip of dry card in the box for art lessons. She held the moon flat while Ning put the strip across the back and fixed the stick to it with tape. The first piece of tape caught on itself. For a moment Ning tried to pull it apart with her teeth. Then she laughed and asked Jia for a new piece.", "佳佳从美术课的材料盒里找出一条干纸板。她把月亮按平，宁宁把纸条横贴在背面，再用胶带固定木棍。第一截胶带自己粘成了一团。宁宁还想用牙齿去扯，随即笑了，向佳佳再要了一截。"],
            ["When the moon rose again, it moved slowly across the screen. The rabbit raised both ears. ‘Look at that,’ Jia said in her rabbit voice. Ning let the moon hang there a little longer. ‘A little help from Earth,’ she answered.", "月亮再次升起来，慢慢划过幕布。兔子竖起两只耳朵。‘快看呀。’佳佳用兔子的声音说。宁宁让月亮在那儿多停了一会儿。‘地球帮了一点忙。’她答。"],
          ],
          proceed: {
            label: ["Carry the repaired moon to the screen", "把修好的月亮带到幕布边"],
            consequence: ["The moon can rise on its handle again.", "月亮又能靠着把手升起来了。"],
          },
          decisionLead: ["Ning gave Jia the stick to see whether the repair would hold for someone else. Jia dipped the moon so low it almost touched the floor. ‘You could do that when I fall over,’ she said. She gave the stick back and wiped the bottom of the moon on her sleeve. There was one little mark left where it had landed.", "宁宁把木棍递给佳佳，想看看换个人拿还牢不牢。佳佳把月亮往下一压，几乎碰到地板。‘等我摔倒的时候，你可以这样演。’她说着，把木棍还回来，用袖子擦了擦月亮的下沿。刚才掉到地板的地方还留了一小道印子。"],
          aftermath: ["At home, Grandma ran a finger along the new strip. ‘Where did you learn to fix a moon?’ Ning turned the circle over so that the bowl of milk faced up. ‘Someone held it still for me.’ Grandma laid the puppet flat to dry and found room on the table for a second bowl.", "回到家，奶奶用手指摸了摸新贴的纸条。‘你在哪儿学会修月亮的？’宁宁把圆片翻过来，让那碗牛奶的图案朝上。‘有人帮我按着。’奶奶把道具平放着晾干，又在桌上腾出一个碗的位置。"],
          outcomes: [
            [
              ["Jia wanted to use the low moon again the next time they played the whole story. Ning put a pencil mark on the new handle where her thumb had been when the rabbit reached it. She gave the puppet to Jia to try.", "佳佳想下回演整出戏时，还让月亮降得那么低。宁宁在新把手上画了一道铅笔印，那是兔子够到月亮时她拇指按着的地方。她把道具交给佳佳试。"],
              ["Jia's thumb stopped on the mark, but the moon still came up too high. She bent her knees until the rabbit could reach. After that they both knew how to do it, even when they swapped parts.", "佳佳的拇指停在记号上，月亮还是高了些。她屈起膝盖，降到兔子够得着那么低。从那以后，两人都知道怎么演了，换过角色也会。"],
            ],
            [
              ["The boy who called out about the cloud asked Ning how she had made the moon lean. She showed him the strong strip on the back and tipped the whole puppet by its handle. ‘You could make it rain as well,’ he said.", "喊月亮在云后面的男孩问宁宁，她是怎么让月亮歪过来的。宁宁给他看背后结实的纸条，握住把手把整个月亮斜了斜。‘还可以让它下雨。’他说。"],
              ["He and his sister brought in a paper cloud the next week. It was too wide for the box. Ning helped them fold in both ends, and the boy cut along the folds to make two little rain clouds.", "下周，他和姐姐带来一朵纸云。纸云太宽，装不进盒子。宁宁帮他们把两头往里折，男孩沿折痕剪下两块，做成两朵小雨云。"],
            ],
            [
              ["After the two cousins had a turn with the moon, Ning noticed how far down the handle the girl had put her hand. At home she found some dry card and made a shorter handle for a new moon.", "表兄妹两个试举过月亮以后，宁宁留意到，女孩的手握在把手很靠下的地方。回到家，她找了些干纸板，又做了一个月亮，给它装了个短些的把手。"],
              ["When the girl came back, she chose the new one. She could turn it herself to show its other side. She asked her cousin to put the rabbit underneath, where it could see the star she had drawn on the back.", "女孩再来时，选了新做的那个月亮。她能自己把它转过去，亮出另一面。她请表哥把兔子放在下面，好让兔子看见她画在背面的星星。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Try lifting the moon in both hands", "试着用双手托起月亮"],
            consequence: ["Ning uses the big shadows her fingers make.", "宁宁把手指的大影子也用上。"],
          },
          hearing: [
            ["Ning put down the stick and placed a hand under each side of the moon. Jia went around to the front. ‘Keep your little fingers out,’ she called. ‘They look like birds.’ Ning tried it and felt the circle slip. She brought one palm farther under it, and a great black wing opened as the moon rose.", "宁宁放下木棍，用两只手托住月亮两边。佳佳绕到幕布前。‘小指伸着，’她喊，‘看着像鸟。’宁宁一试，圆片差点滑走。她把一只手往里托了托，月亮升起来时，旁边张开了一只大黑翅膀。"],
            ["‘Would a bird be strong enough?’ Jia asked. Then she picked up her rabbit and gave it a heavy voice. ‘I've got two birds. They can carry anything.’ Ning lifted her other little finger. The second bird came out on the other side, rather small, and they both laughed.", "‘一只鸟搬得动吗？’佳佳问。她又拿起兔子，用很粗的声音说，‘我有两只鸟。它们什么都搬得动。’宁宁翘起另一只手的小指。第二只鸟从另一边飞了出来，身子小得多。两人都笑了。"],
          ],
          proceed: {
            label: ["Keep the two birds in the picture", "把两只鸟也留在幕布上"],
            consequence: ["Ning can lift the moon without the stick.", "宁宁不用木棍也能举起月亮。"],
          },
          decisionLead: ["Jia tried to take the moon back to the table with the rabbit still in her other hand. Ning caught the circle just before it slid out of her fingers. ‘I can hold the rabbit next time,’ she said. Together they made a flat space among the puppets where a child could get both hands under the moon.", "佳佳一只手还拿着兔子，就想把月亮送回桌上。圆片快从她指间滑掉时，宁宁接住了。‘下次我可以帮你拿兔子。’她说。两个人在一堆道具里腾出一块平地方，好让小孩也能把两只手伸到月亮下面。"],
          resolution: {
            index: 2,
            choice: {
              label: ["Let someone else try lifting the moon", "请别的小朋友来托月亮"],
              consequence: ["The children can choose where to put the moon and ask for a hand if they need one.", "孩子们可以自己选把月亮举到哪儿，举不动时也可以请人帮忙。"],
            },
          },
          aftermath: ["At home, Grandma held her fingers out in front of the kitchen light until Ning showed her where the wings were. Grandma's bird had a very bent neck. It flew over the sugar bowl and came down on the empty stick. ‘A good branch,’ Grandma said.", "回家后，奶奶把手伸到厨房灯前，宁宁指给她看翅膀在哪儿。奶奶变出的鸟，脖子弯得厉害。它飞过糖碗，落在那根空木棍上。‘这根树枝不错。’奶奶说。"],
          outcomes: [
            [
              ["The boy who watched the rabbit fall asked Jia whether the two birds had got tired when Ning brought the moon down. Jia asked him to show her how a tired bird would fly. He let his arms hang right down to his knees.", "看见兔子摔倒的男孩问佳佳，宁宁把月亮放低的时候，那两只鸟是不是累了。佳佳问他，能不能演给她看，累了的鸟怎么飞。他把两条胳膊垂下来，手都快碰到膝盖了。"],
              ["Jia made a tree for the birds to land in. The next time Ning tried the whole story, she had to open her fingers one at a time to make the birds sit down. The little one got its own branch.", "佳佳做了一棵树，好让鸟落在上面。宁宁下回试演整出戏时，得一根一根地张开手指，让两只鸟落下去。小的那只分到了一根自己的树枝。"],
            ],
            [
              ["The boy under the clock wanted to know if the wind had blown Ning's birds crooked too. She let him try holding the moon on his palms. His sister blew softly, and he lifted one finger each time she did it.", "钟表下面的男孩想知道，风是不是也把宁宁的小鸟吹歪了。宁宁让他试着用两只手掌托月亮。他姐姐轻轻吹气。她每吹一下，他就翘起一根手指。"],
              ["Before they left, his sister asked for the smallest bird. He gave her the edge of the moon that kept slipping. She held it with both hands, and he went round to the front to see what came up.", "临走前，姐姐说想演最小的那只鸟。弟弟把月亮老往下滑的那一边交给她。她用两只手托住，他绕到幕布前面，看看会冒出什么影子。"],
            ],
            [
              ["The girl told Ning that her cousin had counted the birds while he held up her elbow. He had seen three. Ning tried the moon in her hands and found a third wing where two of her fingers crossed.", "女孩告诉宁宁，表哥托着她胳膊肘时，数了数那些鸟。他看见了三只。宁宁用手托起月亮试了试，才发现两根手指交叉的地方，有第三只翅膀。"],
              ["The girl drew three birds in her notebook. Her cousin wanted to put a name under each one, so she gave him a page of his own. She kept hers open to show the family how to make the wings.", "女孩在本子上画了三只鸟。表哥想在每只下面写个名字，她就也给了他一页。她把自己那一页摊开，好给家里人看翅膀怎么比。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Meet the families at the door", "去门口见等候的家人"],
        consequence: ["Ning finds out what the young visitors are waiting for.", "宁宁去看看小观众们在等什么。"],
      },
      chapter: {
        title: ["Two Wet Ducks", "两只湿鸭子"],
        text: [
          ["A girl outside was trying to take her boots off without setting a foot on the floor. Ning opened the door to help. Out of each boot dropped a small yellow duck. The girl's father picked up one. ‘So that's where they went.’ The girl held out both hands to get it back.", "门外有个小女孩想脱雨靴，又不肯让脚碰地。宁宁开门去帮她。一只靴子里掉出一只小黄鸭，两只正好一对。女孩的爸爸捡起一只。‘原来你把它们藏在这儿了。’女孩双手伸过去，把鸭子要回来。"],
          ["‘I brought them for the show,’ the girl said. ‘Dad said there might be a river.’ Her father was shaking water off his umbrella. ‘I said the yard might turn into one.’ The girl squeezed both ducks until they made two different sounds. ‘This one's loud and this one's lost,’ she told Ning. She had clearly been making up her own story while she waited.", "‘我带它们来演出的。’女孩说，‘爸爸说可能会有一条河。’她爸爸正把伞上的水甩掉。‘我是说操场可能会变成一条河。’女孩捏了捏两只鸭子，叫声一高一低。‘这只叫得响，那只走丢了。’她告诉宁宁。看来她等在外面时，已经编好了自己的故事。"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Find a dry seat for the ducks", "给小鸭子找个干座位"],
            consequence: ["The girl can watch with both ducks in her lap.", "女孩可以抱着两只小鸭子看演出。"],
          },
          hearing: [
            ["Ning went back in for a chair that had never been out in the rain. She carried it up to the door. The girl sat sideways and put one duck on each knee. ‘Here comes the river,’ she said when her father walked by with his umbrella held out over a puddle.", "宁宁回礼堂找了一把没淋过雨的椅子，搬到门口。女孩侧身坐下，把两只鸭子一边一只放在膝上。爸爸举着伞绕过水洼时，她说，‘河来啦。’"],
            ["‘Do they get scared in the dark?’ Ning asked. The girl looked down at her knees. ‘Only this one.’ She tucked the lost duck under her arm. Ning offered to leave a small light on by the door. The father looked over the top of his umbrella and said, very quietly, ‘Thank you.’", "‘它们怕黑吗？’宁宁问。女孩低头看着膝盖。‘就这一只怕。’她把走丢的那只夹在胳膊底下。宁宁说，可以让门边留一盏小灯。女孩的爸爸从伞沿上方看过来，很轻地说了句‘谢谢’。"],
          ],
          proceed: {
            label: ["Ask for a light by the door", "请老师留一盏门边的灯"],
            consequence: ["Ning and Ms. Qian make a bright spot for anyone who needs it.", "宁宁和钱老师留出一处亮光，谁怕黑都可以过去。"],
          },
          decisionLead: ["Ms. Qian showed Ning which switch would leave the light over the doorway on. Ning tried it. The girl held the lost duck up where it could see the patch of light, then pulled her dry chair just inside the door, level with the first row. She set both ducks in her lap and turned the chair toward the screen all by herself.", "钱老师指给宁宁看，哪个开关能让门上的灯一直亮着。宁宁试了一下。女孩举起走丢的小鸭子，让它看看那片亮光，再把干椅子拉进门，挨着第一排摆。她把两只小鸭子放在膝上，自己把椅子转向幕布。"],
          aftermath: ["At the next school show, the girl carried a little torch in her pocket. She sat by the door and showed it to Ning. ‘For any ducks that come after me,’ she said. Two rows away, a child was already getting up to see what she had.", "下次学校演出时，女孩口袋里装了个小手电。她坐在门边，拿给宁宁看。‘给以后来的小鸭子用。’她说。隔了两排，有个孩子已经站起来，想看她拿的是什么。"],
          outcomes: [
            [
              ["The girl told Ning that the light by the door had let her see which duck she was squeezing when the rabbit came to the stream. Her father had heard the two squeaks but missed what her hands had done.", "女孩告诉宁宁，兔子走到小溪边时，有门边的那点亮光，她看得清自己在捏哪一只鸭子。爸爸听见了两声嘎叫，却没看见她的手在做什么。"],
              ["They tried it again at home. This time she put the ducks on two different chairs and let her father choose which one would speak first. He picked the quiet one and brought his chair closer so he could hear it.", "他们在家又演了一次。这回她把鸭子分开放到两把椅子上，让爸爸选哪只先开口。他挑了叫声轻的那只，把自己的椅子拉近了些，好听清它说什么。"],
            ],
            [
              ["After the ducks answered Bo, the girl wanted to know what the river had looked like from another seat. From the dry chair she could see her father's coat and the two empty seats. Ning took her to the back so she could look again.", "两只鸭子回答过小博以后，女孩想知道，从别的位子看，那条河是什么样的。坐在那把干椅子上，她看得见爸爸的外套和旁边两个空座。宁宁带她到后面再看一次。"],
              ["From there the seats looked like two rocks with a gap between them. The girl asked if she could move one. At the next show she pointed out a place for a second dry chair on the other side of her river.", "从那儿看，两把椅子像两块石头，中间隔着一道缝。女孩问能不能挪一把。下回演出时，她指着自己那条河的另一边，说可以在那里再摆一把干椅子。"],
            ],
            [
              ["The girl asked her father to draw how the big duck had caught up with the little one on the screen. They started on the programme under the light by the door. Her father drew the chair before he drew either duck.", "女孩请爸爸画出幕布上的大鸭子是怎么追上小鸭子的。两人借着门边的灯，在节目单上画起来。爸爸先画了椅子，一只鸭子都还没画。"],
              ["She took the pencil and drew a duck on the seat. Then she put the programme on the dry chair for the child who had been too shy to go behind the screen. He took it home to try with a toy of his own.", "她接过铅笔，在椅面上画了只鸭子。然后她把节目单放在干椅子上，留给那个一直害羞、没敢绕到幕布后面去的孩子。他把它带回家，打算用自己的玩具试试。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Ask to hear the girl's story", "请女孩讲讲她的故事"],
            consequence: ["Ning listens while the ducks look for each other.", "宁宁听两只小鸭子找对方。"],
          },
          hearing: [
            ["The girl set one duck at each end of a bench. One went looking under the bench. The other climbed onto her father's arm. Ning started to ask which duck was which. By then both ducks had fallen onto the floor, and the girl was making a sound like long grass in the wind.", "女孩把小鸭子一头一只摆在长凳两端。一只往长凳底下找，另一只爬上了爸爸的胳膊。宁宁刚想问哪只是哪只，两只已经扑通掉到了地上，女孩嘴里响起风吹长草一样的声音。"],
            ["‘Do they ever meet?’ Ning asked at last. The girl picked them both up, but she made Ning wait while they called to each other. Then she tapped their yellow heads together, gently. ‘They thought they were the only duck in the whole world,’ she said.", "‘它们后来碰面了吗？’宁宁终于问。女孩捡起两只鸭子，却让宁宁等一等，先听它们互相叫了几声。然后她把两只黄色的小脑袋轻轻碰在一起。‘它们都以为全世界就自己这一只鸭子。’她说。"],
          ],
          proceed: {
            label: ["Let the two ducks arrive together", "让两只小鸭子一起进场"],
            consequence: ["Ning asks the girl to bring them both inside.", "宁宁请女孩两只都带进去。"],
          },
          decisionLead: ["The girl brought both ducks as far as the end of the first row and held them up to show Jia. ‘There's a stream in our play,’ Jia said. ‘I could ask them if they've seen anything.’ The girl moved one duck into her father's hand to see how that would work. Ning drew the door almost shut again so she could hear their two squeaks over the rain.", "女孩带着两只小鸭子来到第一排靠边的位置，举起来给佳佳看。‘我们戏里有条小溪。’佳佳说，‘我可以问它们看见了什么。’女孩把一只鸭子放到爸爸手里，想试试两个人怎么演。宁宁把门掩上了些，好盖住雨声，听清两声嘎叫。"],
          resolution: {
            index: 1,
            choice: {
              label: ["Ask the ducks where they saw the moon", "问小鸭子在哪儿看见了月亮"],
              consequence: ["Bo asks the room his question, and the girl and her father send both ducks out to answer.", "小博把问题问给全场听，女孩和爸爸派两只小鸭子来回答。"],
            },
          },
          aftermath: ["A week later the girl came back with a duck in each coat pocket. She told Ning that the lost one had learned to find its way home. ‘How?’ Ning asked. The girl took out the louder duck and put it down between them. ‘It had somebody to listen for.’", "一个星期后，女孩又来了，外套口袋一边一只小鸭子。她告诉宁宁，走丢的那只已经学会找回家的路了。‘怎么找？’宁宁问。女孩掏出嗓门大的那只，放在两人之间。‘它知道该听谁的声音了。’"],
          outcomes: [
            [
              ["The girl told Jia that her ducks had a whole story before the two squeaks at the stream. She asked if the rabbit wanted to hear it from the beginning. This time Jia sat on the bench and put the rabbit on her knee to listen.", "女孩告诉佳佳，在小溪边叫那两声之前，她的鸭子已经有了一整段故事。她问兔子想不想从头听。这回佳佳坐在长凳上，把兔子放在膝盖上一起听。"],
              ["The story took so long that the girl's father had to go back for their boots. When he came in, she asked him to be the long grass. He brushed the tops of the boots together, and Jia made the rabbit stand still in the wind.", "故事讲了好久，爸爸得回去拿他们的靴子。他进来时，女孩请他演长草。他拿两只靴子的靴口蹭了蹭，佳佳让兔子在风里站着，一动不动。"],
            ],
            [
              ["After their answer about the river, the girl asked her father what his duck had seen while hers was swimming. He said he thought it had seen its own feet in the water. She took the ducks to the bathroom to see if he could be right.", "说完在河里看见月亮的事，女孩问爸爸，自己的鸭子在游泳时，他那只又看见了什么。爸爸说，也许看见了自己在水里的脚。她把两只鸭子带到浴室，看看他说得对不对。"],
              ["They filled the washbasin. The bright duck stayed up and the other one rolled straight over. The girl let her father say what that duck saw next. He bent so close to the water that his nose was in the story too.", "他们把洗脸盆放满了水。颜色鲜亮的那只还浮着，另一只一下翻了个身。女孩让爸爸说说那只接下来又看见了什么。爸爸凑水面凑得太近，连鼻子也进了故事。"],
            ],
            [
              ["The girl used to tell both sides of the ducks' story by herself. After watching the shadows touch, she asked Ning to be the little duck. All Ning had to start with was one squeak from the other side of the bench.", "女孩从前一个人把两只鸭子的故事全讲了。看过两只影子碰到一起以后，她请宁宁演小的那只。起头时，宁宁只听见长凳另一头传来一声嘎叫。"],
              ["Ning answered very softly. The girl went quiet so she could hear, then moved her duck under the bench. When her father came to fetch her, she asked him to sit on it so the ducks could be under a bridge.", "宁宁用很轻的声音回了一声。女孩安静下来听，然后把自己的鸭子移到长凳下面。爸爸来接她时，她请他坐到凳子上，这样小鸭子就能待在桥底下了。"],
            ],
          ],
        },
      ],
    },
    {
      choice: {
        label: ["Listen to the sounds with A-Min", "和阿敏一起听配音"],
        consequence: ["Ning helps him make a quiet room sound like a place at night.", "宁宁帮他给安静的礼堂配出夜晚的声音。"],
      },
      chapter: {
        title: ["A Hundred Small Feet", "一百只小脚"],
        text: [
          ["A-Min tapped a pencil on his tin cup. Out in the yard it had made a bright little sound. In the hall it hurt Ning's ears. He turned the cup over on his knee. ‘The rabbit needs to hear something when it's waiting,’ he said. ‘Otherwise Jia just stands there with one hand up.’", "阿敏拿铅笔敲铁皮杯。在操场上，那声音又脆又轻。到了礼堂，却敲得宁宁耳朵疼。他把杯子倒扣在膝头。‘兔子等着的时候，总得听到点什么。’他说，‘不然佳佳就只能举着一只手站在那里。’"],
          ["They sat still. Ning could hear the rain in the pipe outside the window. Someone was walking down the hall with wet shoes. Each step ended in a little squeak. ‘That sounds like a hundred small feet,’ she said. A-Min tried to copy it with his thumb against the cup. It sounded more like one very angry mouse.", "他们坐着没动。宁宁听见雨水流过窗外的管子。有人穿着湿鞋走过走廊，每一步最后都吱一声。‘好像有一百只小脚。’她说。阿敏用拇指蹭铁皮杯，想学那个声音，听起来倒更像一只气坏了的老鼠。"],
        ],
      },
      approaches: [
        {
          choice: {
            label: ["Put the rain into the play", "把雨声放进戏里"],
            consequence: ["A-Min works out how to begin with the sound outside.", "阿敏想办法用外面的声音开场。"],
          },
          hearing: [
            ["Ning opened the top of the window a little. The pipe sounded closer. ‘Wait until it comes back,’ A-Min whispered. They listened while the water ran out, went quiet and started to fall again. He turned his cup right side up. Beside the rain, a single soft tap on the side sounded like someone asking to come in.", "宁宁把窗户上面推开一条缝，管子里的水声近了。‘等它再来。’阿敏小声说。他们听着水流完，静了一阵，又落下来。他把杯子翻过来。在雨声里，杯壁上一声轻敲，像有人在问能不能进来。"],
            ["Jia had walked over to fetch the rabbit. She stopped with her hand halfway to it. ‘Is that my part?’ A-Min tried the tap again. Jia put the rabbit up, slowly enough for Ning to see its ears come out of the dark one at a time.", "佳佳走过来拿兔子，手伸到一半停住了。‘到我了吗？’阿敏又敲了一下。佳佳慢慢举起兔子，慢得宁宁能看见它的耳朵一只接一只从暗处冒出来。"],
          ],
          proceed: {
            label: ["Let the rain be the first sound", "让雨声先响起来"],
            consequence: ["They can start with a few seconds of listening.", "他们可以先安静地听几秒钟。"],
          },
          decisionLead: ["A-Min pulled a chair away from the window before anyone could sit in it and ask to have the window shut. He asked Jia to leave the rabbit's head down until she heard his tap. Jia set it across the back of his chair, ears pointing straight at the open window. ‘It's listening already,’ she said.", "阿敏把窗边的椅子搬开，免得有人坐下后嫌冷，要关窗。他请佳佳听到敲杯声再抬起兔子的头。佳佳把兔子横搭在他的椅背上，耳朵直冲着开了条缝的窗户。‘它已经在听了。’她说。"],
          aftermath: ["On the first dry day after the show, A-Min sat by the same window and waited. Nothing fell through the pipe. Then a bird landed on it, and its feet made three little ticks. Ning saw A-Min put three marks on the back of his hand so he would remember the sound.", "演出后的第一个晴天，阿敏又坐到那扇窗边等着。管子里没有水下来。一只鸟落在管子上，脚爪发出轻轻的三声嗒嗒。宁宁看见阿敏在手背上画了三道，好记住那个声音。"],
          outcomes: [
            [
              ["A-Min asked the girl in the front row how she had known when the rabbit heard something. She said it was the sound from the window. He asked her to come and hear it with the screen down.", "阿敏问第一排的女孩，她怎么知道兔子听见了动静。她说，是听到了窗户那边的声音。他请她在幕布收好以后再来听听。"],
              ["The pipe was still then, so she put her ear to the wall instead. They found a drip on the other side. A-Min put his empty cup under it and asked her to tell him when it sounded too full.", "那会儿管子里没动静，她就把耳朵贴在墙上。两人发现墙那边有个地方在滴水。阿敏把空杯子放在下面，请她听听什么时候听着快满了。"],
            ],
            [
              ["When the child who had first tapped her chair came back, A-Min showed her the window that had let the rain in as a sound. She asked if they could make the moon come back by listening there again.", "最早敲椅子的孩子回来时，阿敏指给她看，雨声是从哪扇窗进来的。她问，他们再到那儿听一回，能不能把月亮听回来。"],
              ["They waited, but it was a dry day. She made one small sound with her shoe against the wall instead. A-Min went to find Bo, who brought the moon out of the bag without asking what part of the play they were doing.", "他们等了等，可那天没下雨。她就拿鞋子在墙上轻轻碰了一下。阿敏去找小博，小博把月亮从书包里拿了出来，也没问他们在演哪一段。"],
            ],
            [
              ["The boy who made the rabbit run asked A-Min what it could hear inside its house. A-Min moved the puppet box nearer the window. He put the rabbit in it and held the lid open a little, just as Ning had done with the window.", "让兔子跑起来的男孩问阿敏，兔子在自己家里能听见什么。阿敏把道具箱挪到离窗近些的地方，把兔子放进去，又把箱盖留了条缝，跟宁宁开窗时一样。"],
              ["The boy asked his grandmother to make the sound of somebody coming to visit. She waited through a whole rush of water in the pipe. When she tapped the lid, the boy pushed it open with the rabbit's nose.", "男孩请奶奶演有人来做客的声音。她等管子里一阵水全流过去了，才敲敲箱盖。男孩用兔子的鼻子把盖子顶开。"],
            ],
          ],
        },
        {
          choice: {
            label: ["Make the sound with empty hands", "试试空着手配音"],
            consequence: ["A-Min puts down the cup and tries a softer sound.", "阿敏放下杯子，试试更轻的声音。"],
          },
          hearing: [
            ["A-Min tapped one finger against his knee. Ning did the same. He added a second finger, then stopped all at once. In the quiet that followed, Ning could almost see something in the grass pulling in its feet. She raised her eyes. ‘Do it again,’ she said.", "阿敏用一根手指敲膝盖，宁宁也跟着做。他又加上一根手指，忽然全停了。周围一静，宁宁几乎能看见草里有什么东西缩回了脚。她抬起眼睛。‘再来一次。’她说。"],
            ["Bo came over and put both hands on his knees. He was a little late each time, which made it sound as if a small animal were trying to catch up with a bigger one. When he noticed Ning watching him, he started to pull his hands away. A-Min kept tapping until Bo joined in again.", "小博过来，把双手放在膝上。他每次都慢一点，听着像一只小动物努力追赶一只大的。发现宁宁在看他，他刚想把手收回去，阿敏继续敲，直到小博又跟上来。"],
          ],
          proceed: {
            label: ["Leave room for Bo's small steps", "给小博的脚步声留一点空"],
            consequence: ["A-Min keeps their new sound, slow steps and all.", "阿敏把这个新声音留下，连慢一点的那几步也留着。"],
          },
          decisionLead: ["Bo tried his small steps on the seat of his chair. A-Min answered from the floor. ‘I can hear you from up here,’ Bo said. He brought the chair over to the screen so someone could sit close enough to try it with them.", "小博在椅面上敲出自己的小脚步声，阿敏敲着地板回应。‘我坐这儿听得见你。’小博说。他把椅子搬到幕布边，这样有人想跟他们一起敲，就能坐得近一点。"],
          aftermath: ["The following Monday, A-Min and Bo sat together on the low wall at school. They had turned their empty hands into a chase between one old dog and six very fast chickens. Ning could tell which was which before either of them told her.", "下个星期一，阿敏和小博并排坐在学校的矮墙上，空着手敲出一只老狗追六只快脚鸡的声音。他俩还没开口解释，宁宁就听出了哪个是狗，哪些是鸡。"],
          outcomes: [
            [
              ["A-Min wanted the little footsteps to be heard from the front row, as they had been when the rabbit stopped to listen. He asked Bo to sit up front while he tried them alone. Bo said he could hear the big steps but there was nothing coming after them.", "阿敏想让坐第一排的人也能听见那些小脚步，就像兔子停下来听的时候一样。他请小博坐到前面，自己先敲一回。小博说，只听得见大的脚步，后面什么也没有跟上来。"],
              ["A-Min brought a spare chair for him and tried again. He kept his own taps low until Bo came in. They asked Jia to sit out front next, and she guessed there were two animals before the rabbit even turned its head.", "阿敏给他搬了把空椅子过来，又试了一回。小博跟进来以前，他一直敲得很轻。接着两人请佳佳坐到前面。兔子还没转头，她就猜到有两只动物。"],
            ],
            [
              ["The child who had answered by tapping asked A-Min if the moon could go away again. He showed her how Bo's smaller steps came after his. She tried it the other way, going first with one finger and waiting for him to follow.", "用手敲椅子回答过的孩子问阿敏，月亮还能再走远吗。阿敏敲给她听，小博的小脚步是怎么跟在他后面的。她倒过来试，只用一根手指先敲，等他跟上。"],
              ["They went all the way down the row, moving to another chair each time. At the end the child could hardly hear A-Min. She waved to Ning to lower the moon the rest of the way.", "两人一路敲过整排座位，每敲一次就换一把椅子。到了排尾，那孩子几乎听不见阿敏了。她朝宁宁挥挥手，示意她把月亮再放低，直到看不见。"],
            ],
            [
              ["The grandmother who had given the rabbit feet asked A-Min how many steps it took to get home. He tapped four on his knee. Bo added one a little late. ‘That's the doorstep,’ she said, and showed the boy where to lift the rabbit's foot.", "给兔子配过脚步声的奶奶问阿敏，兔子要走几步才能到家。他在膝盖上敲了四下。小博稍晚一点又补了一下。‘这是门槛。’奶奶说着，指给男孩看，兔子的脚该在哪儿抬起来。"],
              ["The boy drew a doorstep on some spare card and brought it to school. This time he asked his grandmother to move the rabbit. He sat close to A-Min so he could give her the last step himself.", "男孩找了块剩下的纸板，在上面画了道门槛，带到学校。这回他请奶奶来演兔子，自己挨着阿敏坐，好亲手给她敲出最后那一步。"],
            ],
          ],
        },
      ],
    },
  ],
  hearingTitle: ["One Last Try", "再试一遍"],
  decision: {
    title: ["At the Door", "门开之前"],
    text: [
      ["Ms. Qian checked the hall clock. ‘Ten minutes until we have to start clearing the room. We can let everybody in now.’ Ning could see the families making a narrow path for a late arrival with a green umbrella. One child sat down on the floor. His mother sat beside him. She looked tired in a way you could notice even through a door.", "钱老师看了看礼堂的钟。‘还有十分钟就得开始收拾。现在可以让大家进来了。’宁宁看见等在外面的家人让出一条窄道，好让一个撑绿伞的迟到的人走过来。一个孩子坐到了地上，妈妈也挨着他坐下。隔着一扇门都看得出来，她很累。"],
      ["Jia held up the rabbit. ‘We can fit the whole play in if I stop making the rabbit walk around that tree three times.’ A-Min thought about it. ‘Or we just do the last scene. The kids can answer when Bo asks where the moon is.’ Bo looked at both of them. ‘We could let them try the puppets, too,’ he said. ‘Somebody else could be the rabbit.’ Jia covered the rabbit's ears with two fingers. ‘She heard that.’", "佳佳举起兔子。‘兔子别再绕那棵树转三圈，整出戏就演得完。’阿敏想了想。‘也可以只演最后一场。小博问月亮在哪儿的时候，让小孩们来答。’小博看看这个，又看看那个。‘也能让他们试试道具。’他说，‘换别人来演兔子。’佳佳用两根手指捂住兔子的耳朵。‘它听见啦。’"],
      ["They laughed, and outside someone knocked as if the laugh were a sign to come in. Ning put her hand on the door. She thought of Grandma cutting out the circle at the table. She had made the first cut herself and then passed the scissors across to Ning.", "几个人笑起来。门外有人敲了敲门，好像听见笑声，就到了进来的时候。宁宁把手放到门上，想起奶奶坐在桌边剪那个月亮。第一刀是奶奶剪的，接着，她把剪刀递给了宁宁。"],
    ],
  },
  resolutions: [
    {
      label: ["Play the whole story", "把故事从头演到尾"],
      consequence: ["The four friends put on the play they made for Family Day.", "四个伙伴演出原本为家庭日准备的那出戏。"],
    },
    {
      label: ["Ask the room for an answer", "把最后一个问题问给全场"],
      consequence: ["They play the last scene and let the audience help find the moon.", "他们演最后一场，请观众一起找月亮。"],
    },
    {
      label: ["Let the visitors try the puppets", "请观众来试试皮影"],
      consequence: ["The children can make new pictures on the screen.", "孩子们可以用幕布照出新的影子。"],
    },
  ],
  endings: [
    [
      {
        title: ["The Question in the Quiet", "安静下来后的那句话"],
        text: [
          ["The rabbit had crossed the field and asked the tree and the stream for help when Ning saw Bo at the edge of the screen. There were people in every row. Someone was still taking off a coat. Ning moved half a step toward him, ready to give him his first word. Bo looked past her toward the last row and put his hand up, just a little. She stopped.", "兔子已经走过田野，问了大树，又问了小溪。宁宁这时看见小博站在幕布边。每一排都坐了人，有人还在脱外套。她朝他挪了半步，正要帮他起个头。小博越过她望向最后一排，手抬起一点点。宁宁站住了。"],
          ["‘Has anybody seen the moon?’ he asked. A child at the front pointed at the screen, where the moon was only just coming up. The woman beside him gently lowered his hand. ‘Let him see it,’ she whispered. Ning had never heard an audience go quiet so quickly. The rabbit's head turned, and for a moment Ning could forget that Jia was holding it.", "‘有人看见月亮了吗？’他问。前排有个孩子指着幕布，月亮才刚冒出来一点。他旁边的女人轻轻放下他的手。‘让他自己看见。’她低声说。宁宁从没见过观众一下子安静成这样。兔子转过头，那一刻宁宁都忘了是佳佳在举着它。"],
          ["When the hall lights came back on, Bo picked up his coat from its chair. ‘You were about to say it for me,’ he said. Ning pulled a corner of the coat straight. ‘I was.’ Bo put one arm into his sleeve and held the other one out until she helped him find it. ‘I saw you stop,’ he said.", "礼堂的灯重新亮起来，小博从椅子上拿起外套。‘你刚才差点就替我说了。’他说。宁宁把外套一角扯平。‘是呀。’小博伸进一只袖子，另一只手伸着，等她帮忙找袖口。‘我看见你停住了。’他说。"],
        ],
      },
      {
        title: ["Questions from the Floor", "台下冒出来的问题"],
        text: [
          ["Bo asked his question after the rabbit explained that it had been looking all night. For a moment there was no answer. Ning looked down. A child was on the floor near the screen, peering under the cloth. ‘Is it under here?’ the child asked. ‘I lose things under the sofa all the time.’", "兔子说自己已经找了一整夜，小博这才问出那句话。一时没人回答。宁宁低头一看，有个孩子趴在幕布旁的地上，往布底下瞧。‘在下面吗？’孩子问，‘我的东西老是掉到沙发底下。’"],
          ["Bo looked at the space beneath the cloth. ‘What else do you keep there?’ The child thought hard. ‘A sock and three cars.’ Someone in the second row laughed. The child's mother put up her hand. ‘Try the sky,’ she said, and Bo made a great show of lifting his head. Ning raised the moon as he turned. Now some of the little ones were pointing up at the ceiling too.", "小博也瞧了瞧布下面。‘那里还有什么呀？’孩子认真想了想。‘一只袜子，三辆小汽车。’第二排有人笑了。孩子的妈妈举起手。‘到天上找找吧。’她说。小博把头仰得高高的。他转过来，宁宁把月亮举起。有几个小孩这时也指起了天花板。"],
          ["Afterward, Bo held the door for the mother and child. The child stopped in front of him. ‘Do you know where my sock is, then?’ Bo took a long breath. ‘Have you asked the rabbit?’ he said. Ning had to turn away to hide her smile. Bo had made up the line while she was standing right beside him.", "散场后，小博扶着门送那对母子出去。孩子在他面前停住。‘那你知道我的袜子在哪儿吗？’小博吸了一长口气。‘你问过兔子了吗？’他说。宁宁转过脸，偷偷地笑了。她就站在小博身边，那句话是他自己想出来的。"],
        ],
      },
      {
        title: ["Bo's Turn to Listen", "这次轮到小博听"],
        text: [
          ["The first girl at the screen wanted a line of her own. Bo offered her his. She said it so fast that the children waiting in the hall heard only the word moon. She looked at him over the top of the screen. ‘Can I go again?’ she asked. Bo nodded and sat down in the nearest chair. ‘I'll listen from here.’", "第一个到幕布边的女孩想说句台词。小博就把自己的那一句借给她。她说得太快，礼堂里等着的孩子只听见‘月亮’。她从幕布上方望向小博。‘我能再来一次吗？’她问。小博点头，在最近的椅子上坐下。‘我在这里听。’"],
          ["On her second try she changed the line. ‘Moon, can you come to my house?’ Ning held the moon still. ‘You can sleep in my bed,’ the girl added, and a few people laughed. The girl seemed ready to stop. Bo put his feet out in front of him. ‘Where will you sleep?’ he asked. It took her another moment to decide. ‘With my brother. He has the top bed.’", "女孩第二次把台词改了。‘月亮，你能到我家来吗？’宁宁稳稳地举着月亮。‘你可以睡我的床。’女孩又说。有几个人笑起来。她好像准备停了。小博把双脚往前一伸。‘那你睡哪儿？’他问。女孩又想了一会儿。‘跟我哥哥睡。他在上铺。’"],
          ["Ms. Qian asked them to clear the room. The girl helped fold the screen and told Bo exactly how high her brother's bed was. Bo listened while one corner of the cloth slid out of his hand. Ning caught it. They carried the screen out together, the girl walking ahead to hold the door.", "钱老师请他们收拾礼堂。女孩帮忙折幕布，还跟小博说起哥哥的床到底有多高。小博听得认真，布的一角从手里溜了出去。宁宁接住。两人一起抬着幕布出去，女孩走在前面给他们扶门。"],
        ],
      },
    ],
    [
      {
        title: ["A Little Lower", "再低一点"],
        text: [
          ["Ning had kept the moon up high every time they practised at home. That was where a moon belonged. In the hall she watched Jia hold the rabbit on its back, with all four feet in the air. The rabbit had been looking so hard that it had fallen over. A young boy laughed. Then he pulled his feet onto his chair as if the rabbit might fall right off the screen.", "在家练习时，宁宁每次都把月亮举得很高。月亮本来就该挂在高处。到了礼堂，她看着佳佳让兔子仰躺着，四脚朝天。兔子找得太起劲，摔了一跤。有个小男孩笑了，把脚缩到椅子上，仿佛兔子真会从幕布上摔下来。"],
          ["At Bo's question, Ning let the moon sink until its shadow met the rabbit's back. Jia went very still. Then she put the rabbit's feet down again, one at a time. ‘It's close enough to touch,’ the boy told the woman beside him. ‘Go on, rabbit.’ Jia lifted one paw. Ning held the moon right there.", "小博问出那句话，宁宁让月亮往下落，落到影子挨着兔子的背。佳佳一动不动。接着，她让兔子的脚一只一只踩回地面。‘这么近，摸得到。’男孩对身旁的女人说，‘快呀，兔子。’佳佳抬起一只爪子，宁宁就让月亮停在那儿。"],
          ["After the hall emptied, Jia came around to the back and held the rabbit out. Ning put the moon beside it on the floor. ‘Did you see its paw move?’ Jia asked. Ning had seen it, and still she asked Jia to show her again. With nobody there to hurry them, the rabbit touched the moon twice.", "礼堂空了以后，佳佳绕到幕布后面，把兔子举出来。宁宁把月亮放到它旁边的地板上。‘你看见它爪子动了吗？’佳佳问。宁宁看见了，还是请她演一遍。周围没人催，兔子摸了两次月亮。"],
        ],
      },
      {
        title: ["Behind the Cloud", "云背后"],
        text: [
          ["When Bo asked where the moon was, a boy under the clock said he knew. His older sister caught his sleeve, but he called out anyway. ‘It's behind a cloud. You have to wait for the wind.’ Ning could hear the rain on the roof. She set the moon down for a moment and saw the large grey piece of card they used for the field.", "小博问月亮在哪儿，墙上钟表下面有个男孩说他知道。他姐姐揪了揪他的袖子，他还是喊了出来。‘在云后面。要等风来。’宁宁听见雨打在房顶上。她先把月亮放下，看见演田野用的那块大灰纸板。"],
          ["Jia followed her eyes and raised the card. At the front Bo began to blow. The children joined in. The sister pushed her own hair out of her eyes with one hand and began to blow too. Ning lifted the moon as the grey shape moved away. It was a little crooked. ‘That's the wind,’ the boy told everyone, even before Jia opened the rabbit's mouth.", "佳佳顺着她的目光看过去，把纸板举起来。幕布前的小博开始吹气。孩子们也跟着吹。姐姐一手拨开眼前的头发，也吹起来。灰影移开，宁宁举起月亮。月亮有点歪。佳佳还没来得及让兔子开口，男孩就跟大家解释，‘风把它吹歪了。’"],
          ["Afterward the sister waited while her brother asked to see the moon. Ning turned it over in both hands. He looked closely at the bowl of milk. ‘Why does it have breakfast on it?’ His sister took a deep breath. Ning thought she might tell him to stop asking. ‘Maybe it stays up all night too,’ she said.", "散场后，弟弟想看看月亮，姐姐便等在旁边。宁宁双手把月亮翻过来。他凑近看了看那碗牛奶。‘它上面怎么还有早餐？’姐姐深深吸了一口气，宁宁以为她要叫他别问了。‘也许它也一晚上没睡呢。’姐姐说。"],
        ],
      },
      {
        title: ["Who Can Carry It?", "谁来托住月亮？"],
        text: [
          ["A girl and her older cousin came around the screen together. The girl chose the moon. Her cousin watched her try to lift it high enough to see the shape. ‘All the way up,’ he said, and reached for it. Ning almost caught his wrist. She let her hand fall and asked the girl where she wanted the moon to go.", "一个女孩和比她大的表哥一起绕到幕布后面。女孩选了月亮。她试着往高处举，好照出轮廓。表哥看了看，说，‘再举高点。’他伸手就要拿。宁宁差点握住他的手腕，又把手放了下来，问女孩想让月亮去哪儿。"],
          ["‘Over there, above the rabbit.’ The girl could just reach the spot, but she couldn't hold it there for long. ‘Wait,’ her cousin said. He put his hand under her elbow. The moon stayed above the rabbit. On the other side of the screen someone began to clap. The girl leaned against her cousin, giggling, until he had to put his other hand out as well.", "‘到那边，兔子头顶上。’女孩勉强够得到那个位置，却举不了多久。‘等等。’表哥说，把手托在她的胳膊肘下面。月亮停在兔子上方。幕布另一边，有人拍起手。女孩靠在表哥身上咯咯笑，表哥只好又伸出一只手。"],
          ["When Ms. Qian asked them to hurry, the girl brought the moon back to Ning. The cousin held the lamp cord while Ning cleared the table. For a few seconds all three of them could see a round white moon reflected in the dark window. Then he pulled the plug and the window turned back into a window.", "钱老师过来请他们快些，女孩便把月亮交还给宁宁。宁宁收桌子时，表哥帮忙拿着灯的电线。有那么几秒钟，三个人都看见黑窗玻璃里映着一个白白的圆月亮。随后他拔掉电源，窗户又成了窗户。"],
        ],
      },
    ],
    [
      {
        title: ["Something in the Water", "水里好像有东西"],
        text: [
          ["The girl kept both ducks in her lap while the rabbit went looking through the field. At the end of the first row, Ning could just see the girl's fingers moving. When the rabbit stopped by the stream, a duck gave one small squeak. Farther back, a man turned his head.", "兔子在田野里找来找去，女孩把两只鸭子都留在膝盖上。宁宁隐约看见，第一排靠边的地方，女孩的手指动了动。兔子在小溪边停住时，一只鸭子轻轻叫了一声。后面有个男人转过头来。"],
          ["Jia turned the rabbit's ears toward the girl. ‘Something in the water,’ she said. There was a silence. Then a second squeak came, lower than the first. ‘Two things,’ said the rabbit. The girl's father was looking at his daughter. By the time the moon came up, so was the man farther back, and his face had softened.", "佳佳把兔子的耳朵转向女孩。‘水里好像有东西。’她说。安静了一会儿，又响了一声，比第一声低。‘有两个东西。’兔子说。女孩的爸爸正看着女儿。月亮升起来时，后面那个男人也在看她，脸上的表情柔和下来。"],
          ["At the end the girl carried her ducks up to Jia. She held one near the rabbit's nose so the two could meet. Ning's first thought was to straighten the little pile of chairs beside them. She left it for a moment. There was time to watch one animal introduce another.", "演完，女孩带着两只小鸭子走到佳佳面前。她把一只送到兔子鼻子旁，让它们见上一面。宁宁本来想把旁边那几把叠得歪歪的椅子摆正，还是先放下了。看一只小动物介绍另一只，用不了多少时间。"],
        ],
      },
      {
        title: ["An Answer on the Water", "水面上的回答"],
        text: [
          ["The girl raised her ducks as soon as Bo asked his question. For a moment Ning could see only two yellow heads above the first row. ‘They saw it in their river,’ the girl said. Her father lowered his own raised hand. ‘And?’ he said, from somewhere near her shoulder.", "小博刚问完，女孩就把两只小鸭子举了起来。宁宁一时只能看见第一排上方冒出两个黄脑袋。‘它们在河里看见了。’女孩说。她爸爸放下自己刚举起来的手，在她肩膀旁问，‘然后呢？’"],
          ["‘We thought we could swim to it,’ said the girl. Her father looked surprised at that we. He held out a hand. She gave him the duck that made the deeper sound. They moved the ducks slowly over the empty seats beside them, and Bo leaned forward to look at the water they were making out of air. Ning brought the moon up when he finally looked overhead.", "‘我们还以为能游过去呢。’女孩说。爸爸听到这个‘我们’，愣了一下。他伸出手，女孩把叫声低一些的那只递给他。两只小鸭子慢慢游过旁边的空位。小博探身去看他们凭空变出的水。他终于仰起头时，宁宁把月亮举了起来。"],
          ["At the door, the father asked his daughter whether the ducks got tired swimming all that way. She put the darker-voiced duck back in his hand. ‘You tell me,’ she said. He made it give one long, tired squeak, and she laughed all the way to the school gate.", "走到门口，爸爸问女儿，小鸭子游了那么远，累不累。她把叫声低一些的那只又放回他手里。‘你告诉我吧。’她说。他捏出一声又长又累的嘎叫。女孩一直笑到了校门口。"],
        ],
      },
      {
        title: ["The Ducks Take the Lamp", "小鸭子来演了"],
        text: [
          ["On the screen the ducks were exactly the same size. The girl took them away and brought them back one at a time, setting the louder one a little closer to the lamp. It grew as big as a goose. She hugged it in surprise, and it vanished from the screen. The children watching cried out for it to come back.", "幕布上的两只小鸭子一模一样大。女孩把它们收回去，再一只一只拿过来，让叫得响的那只靠灯近一点。它顿时长得像鹅一样大。女孩吃了一惊，一把抱住它，影子就从幕布上消失了。看着的孩子们纷纷喊它回来。"],
          ["‘Now they'll never find each other,’ she told Ning. Ning saw the girl's father begin to stand. Before he could speak, Bo pulled over an empty chair so the girl could put the smaller duck on its seat. She did so. Then she moved the other duck slowly back until the two shadows touched. Nobody in the hall had to ask which one was lost anymore.", "‘这下它们再也找不到对方了。’女孩对宁宁说。宁宁看到她爸爸要站起来。他还没开口，小博拉来一把空椅子，让女孩把小一点的鸭子放到椅面上。女孩照做了，再慢慢把另一只往后移，直到两个影子碰在一起。礼堂里再也没人需要问走丢的是哪一只。"],
          ["When the girl left, she put a duck in each of her father's coat pockets. The two yellow heads bobbed as he walked. She held his hand with both of hers. Ning watched them from the steps, trying to hear the beat of their feet and picture the little yellow heads on a screen.", "女孩走的时候，把两只小鸭子分别塞进爸爸外套的两个口袋里。爸爸走起来，两个黄脑袋一颠一颠。女孩用两只手牵着他的手。宁宁站在台阶上，听着父女俩的脚步，想象小黄鸭的脑袋在幕布上摇晃的样子。"],
        ],
      },
    ],
    [
      {
        title: ["The Long Wait", "等了好一会儿"],
        text: [
          ["When the rabbit reached the stream, Jia held it very still. Ning was ready to move the moon, and her hand was beginning to get tired. A-Min leaned his head to one side. She took a breath and waited with him. The room was quiet enough to hear a child turning a page in the Family Day programme.", "兔子到了小溪边，佳佳让它静静地站着。宁宁已经准备把月亮移上去，手开始发酸。阿敏侧头听着。她吸了一口气，和他一起等。礼堂里安静得能听见有个孩子在翻家庭日的节目单。"],
          ["Something small sounded in the quiet. A girl in the first row sat up. ‘It heard that,’ she whispered. Jia turned the rabbit's ears very slowly. Ning had been watching for her turn, but now she was watching the ears too. By the time she raised the moon, the girl had leaned so far forward that her head cast a shadow of its own.", "安静里传来一点细小的声音。第一排有个女孩直起身。‘它听见了。’她轻声说。佳佳慢慢转动兔子的耳朵。宁宁本来只留心什么时候轮到自己，这时也看进去了。等她举起月亮，那个女孩已经把身体探得太靠前，连脑袋都照到了幕布上。"],
          ["When the play ended, Ning found A-Min leaning over to see whether the girl was still there. ‘What was she hearing?’ he asked. Ning shrugged. ‘The same thing we were, I think.’ He smiled and lifted one end of the box of puppets. Ning took the other. As they went out, they had to turn the box sideways to fit it through the door.", "演完后，阿敏探出身，想看看那个女孩还在不在。‘她听见什么了？’他问。宁宁耸了耸肩。‘大概和我们听到的一样。’他笑了，抬起装道具的箱子一头。宁宁抬另一头。出去时，他们得把箱子转个方向，侧着才过得了门。"],
        ],
      },
      {
        title: ["Can You Hear It?", "你听见了吗？"],
        text: [
          ["A-Min stayed behind the screen when Bo asked his question. Two people answered at once. One had seen the moon over the shed, and the other said it had gone home. Then someone at the back said, ‘I can hear it.’ Ning looked at the moon in her hand. It had never made a sound in any of their rehearsals.", "小博问出那句话时，阿敏还待在幕布后。两个人抢着回答，一个说在棚子上头看见过月亮，另一个说月亮回家了。接着，后排有人说，‘我听得到。’宁宁看了看手里的月亮。练了这么多次，它还从没发出过声音。"],
          ["A-Min made a small sound, then waited. When he made it again, a child copied it against the side of her chair. Two more children joined her. Bo looked from one to the other. ‘It's getting close,’ he said. Ning lifted the moon one bit at a time, as if it really had to travel all that way in the dark.", "阿敏弄出一点轻响，停下来等了等。他又响了一声，有个孩子在椅子侧面学着敲，另两个孩子也加进来。小博看看这个，又看看那个。‘它快到了。’他说。宁宁一点一点把月亮举起来，好像它真得在黑暗里走完那么长一段路。"],
          ["As the music class came into the hall, the first child tried her sound one more time. A-Min answered it while he and Ning carried out the screen. The child heard him and called her friend back from the door. ‘There it is again,’ she said. The moon was already back in Ning's schoolbag.", "音乐课的同学走进礼堂时，最早敲椅子的孩子又试了一次。阿敏和宁宁正往外搬幕布，阿敏回了她一个声音。孩子听见，把走到门边的朋友叫了回来。‘它又来了。’她说。那时，月亮已经回到了宁宁的书包里。"],
        ],
      },
      {
        title: ["Paws on the Floor", "踩过地板的小爪子"],
        text: [
          ["A boy wanted to show the rabbit running home, but each time he moved it along the screen it seemed to be flying. ‘It has to touch the ground,’ he told A-Min, as if the rabbit were refusing to do it. His grandmother held up two fingers. ‘Give it some feet, then,’ she said. She walked her fingers along the seat of her chair.", "有个男孩想演兔子跑回家，却每次把兔子移过幕布时，都像在飞。‘脚得沾地。’他对阿敏说，好像是兔子不肯听话。他奶奶竖起两根手指。‘那就给它脚呀。’她说着，让两根手指在椅面上走起来。"],
          ["A-Min put a hand down on the floor and made quick little sounds to go with the fingers. The boy tried again. This time the rabbit came down on every step. His grandmother's fingers slowed, and the rabbit slowed too. When it got to the corner of the screen, he looked around as if there ought to be a door there.", "阿敏把一只手放到地板上，敲出细碎的小响，跟奶奶的手指合拍。男孩又试了一次。这一回兔子每一步都落地。奶奶的手指走慢了，兔子也慢下来。跑到幕布角上时，男孩四处看看，像在找本该有的一扇门。"],
          ["‘Here,’ Ning said, and held back a corner of the cloth. The rabbit walked straight through. The grandmother knocked on the seat of her chair twice. ‘You're home,’ she said. When the hall was empty a few minutes later, Ning held the real door open for her and heard the same small rhythm in the steps she took down the hall.", "‘在这儿。’宁宁说，掀起幕布一角。兔子就直直地走了进去。奶奶敲了两下椅面。‘到家了。’她说。几分钟后，礼堂空了，宁宁扶住真正的门让她出去，听见她走过走廊的脚步，也是一样轻轻的节奏。"],
        ],
      },
    ],
  ],
} satisfies BookStory;

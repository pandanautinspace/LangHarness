"""Builds app/src/main/assets/stress.txt from the OpenRussian CSV files.

    python tools/stress.py <folder with nouns.csv, verbs.csv, adjectives.csv, others.csv>

Source: https://github.com/Badestrand/russian-dictionary (CC BY-SA 4.0; so is the list made from it).
One word form per line, in windows-1251 to halve the size, sorted by its bytes, with ' after the stressed vowel. A form with two possible stresses
(замок) or none given has no mark: it is a real word, but the app won't claim to know its stress.
"""
import csv, re, sys
VOWELS = 'аеиоуыэюяё'
forms = {}
for name in ('nouns', 'verbs', 'adjectives', 'others'):
    with open(f'{sys.argv[1]}/{name}.csv', encoding='utf-8', newline='') as f:
        rows = csv.reader(f, delimiter='\t', quoting=csv.QUOTE_NONE)
        next(rows)
        for row in rows:
            for i, cell in enumerate(row):
                if i in (2, 3): continue  # translations
                for w in re.findall(r"[а-яё']+", cell.lower()):
                    bare = w.replace("'", '')
                    if not bare: continue
                    seen = forms.setdefault(bare, set())
                    marks = [m.start() for m in re.finditer("'", w)]
                    if 'ё' in bare or sum(c in VOWELS for c in bare) < 2 or len(marks) != 1 or bare[marks[0] - 1] not in VOWELS: continue
                    seen.add(marks[0])
# Everyday words whose forms the CSV files leave out.
EXTRA = """
меня' мне мной мно'ю тебя' тебе' тобо'й тобо'ю себя' себе' собо'й собо'ю его' него' ему' нему' им ним нём её неё ей ней е'ю не'ю
нас нам на'ми вас вам ва'ми их них им ним и'ми ни'ми кого' кому' кем ком чего' чему' чем чём никого' никому' нике'м ничего' ничему' ниче'м
не'кого не'кому не'чего не'чему кого'-то кому'-то ке'м-то чего'-то чему'-то че'м-то
мой моя' моё мои' моего' моему' мои'м моём мое'й мое'ю мою' мои'х мои'ми твой твоя' твоё твои' твоего' твоему' твои'м твоём твое'й твою' твои'х твои'ми
свой своя' своё свои' своего' своему' свои'м своём свое'й свою' свои'х свои'ми
наш на'ша на'ше на'ши на'шего на'шему на'шим на'шем на'шей на'шу на'ших на'шими ваш ва'ша ва'ше ва'ши ва'шего ва'шему ва'шим ва'шем ва'шей ва'шу ва'ших ва'шими
э'тот э'та э'то э'ти э'того э'тому э'тим э'том э'той э'ту э'тих э'тими весь вся всё все всего' всему' всем всём всей всю всех все'ми
сам сама' само' са'ми самого' самому' сами'м само'м само'й саму' сами'х сами'ми чей чья чьё чьи чьего' чьему' чьим чьём чьей чью чьих чьи'ми
один одна' одно' одни' одного' одному' одни'м одно'м одно'й одну' одни'х одни'ми два две двух двум двумя' три трёх трём тремя' четы'ре четырёх четырём четырьмя'
пяти' пятью' шести' шестью' семи' семью восьми' восемью девяти' девятью' десяти' десятью' двадцати' тридцати' сорока' ста о'ба о'бе обо'их обе'их обо'им обе'им
бу'ду бу'дешь бу'дет бу'дем бу'дете бу'дут был была' бы'ло бы'ли будь бу'дьте есть е'ду е'дешь е'дет е'дем е'дете е'дут
го'ды годо'в года'м года'ми года'х не'сколькими двои'х двои'м трои'х онла'йн подка'ст подка'сты подка'ста аккау'нт аккау'нта аккау'нты
люде'й лю'дям людьми' лю'дях дете'й де'тям детьми' де'тях скольки'х не'скольких мно'гих мно'гим мно'гими
"""
for w in re.findall(r"[а-яё']+", EXTRA):
    bare = w.replace("'", '')
    forms[bare] = {w.index("'")} if "'" in w else set()
# Text often spells ё as е. Accept that, without claiming a stress.
for bare in [b for b in forms if 'ё' in b]:
    forms.setdefault(bare.replace('ё', 'е'), set()).add(-1)
def line(b):
    at = forms[b]
    if len(at) != 1 or -1 in at: return b
    n = next(iter(at))
    return b[:n] + "'" + b[n:]
with open('app/src/main/assets/stress.txt', 'w', encoding='cp1251', newline='\n') as out:
    out.write('\n'.join(line(b) for b in sorted(forms, key=lambda b: b.encode('cp1251'))) + '\n')
print(len(forms), 'forms,', sum(1 for b in forms if "'" in line(b)), 'with a stress')

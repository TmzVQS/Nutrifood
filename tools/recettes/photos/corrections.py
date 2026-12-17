"""Corrections faites à l'œil : (planche, numéro) → ce que la photo doit montrer. Sortie : corrections.json {id: description}"""
import json
SP='a heap of ground spices mix'; MU='stuffed mushrooms baked'
X={0:{4:'pasta with smoked salmon and cream',14:'pasta with smoked salmon and cream',7:SP,11:'vinegar in a glass bottle',16:SP,18:'ground black pepper',19:'ball of millet porridge dough',20:'mini burgers sliders',22:SP,23:'celery sticks with peanut butter',25:'vanilla milkshake in a glass',27:MU,29:'green cocktail in a glass',31:'cooked green asparagus on a plate',33:'brown sauce in a sauce boat',36:SP,38:'sausage rolls in puff pastry',42:'meat stew with mushrooms',43:'cooked whole artichoke',47:'grilled salmon steak',53:'grilled shrimp skewers',59:'red chili powder',68:'balsamic vinegar dark sauce',69:'traditional african millet beer in a calabash',71:MU,73:'grilled peaches dessert',79:'curry paste',82:SP,88:'brown sauce in a sauce boat',89:'chocolate cookie cream pie',96:SP},
100:{1:'baked apples dessert',3:'chopped fresh green herbs',4:SP,59:'coffee buttercream frosting',72:'beaten egg yolks in a bowl',84:MU,85:'red chili powder',88:SP,91:'fried cheese croquettes'},
200:{10:'grilled radicchio',12:MU,19:SP,21:'fried breaded shrimp',31:'linguine pasta with vegetables',32:SP,38:'caramel sauce',52:'garlic soup with bread',69:'grilled barbecue chicken',95:SP},
300:{22:'taffy candy pieces',37:SP,41:'diced fresh tomatoes',79:'linguine pasta with vegetables',84:'broccoli patties'},
400:{1:'glass of apple aperitif',34:'chickpea salad',41:'crab cakes on a plate',71:'olive oil with garlic in a bottle',79:SP,91:'pork cutlet with tomato sauce and melted mozzarella',94:'dried mango slices',98:'lamb chops with herbs'},
500:{3:'kenkey fermented corn dough wrapped in husk',50:'chickpea salad',93:'grilled salmon fillet'}}
out={}
for k,d in X.items():
    ids=json.load(open(f's{k}.json'))
    for n,q in d.items(): out[ids[n]]=q
x2=json.load(open('x200.json')); out[x2[42]]='chocolate cake slice'
import gzip,re
for r in json.load(gzip.open('recettes-base.json.gz')):
    if not r.get('img') and r['id'] not in out and re.match(r"(Mélanges? (d.épices|pour|sec|de BBQ)|Assaisonnement|Épices|Poudre d)",r.get('at') or r['t']): out[r['id']]=SP
json.dump(out,open('corrections.json','w'),ensure_ascii=False,indent=0); print(len(out))

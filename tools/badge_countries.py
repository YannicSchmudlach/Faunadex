"""Country badges: code -> (animal, three flag colours, sight). Sights stand on y = 100 of a 100 x 100 field."""
from badge_draw import C, G, INK, L, P, R, ROOF, SHADE, WALL, WHITE

# animal -> (drawing on a 100 x 100 field, species it stands for); the older ones are in badge_animals.json
ANIMALS = {}

COUNTRIES = {
    "DE": ("reh", ("#14211B", "#D2242A", "#FFC61A"),
           R(4,94,92,6,SHADE)+''.join(R(x,52,8,42) for x in (8,24,40,54,70,84))+R(4,42,92,11,SHADE)+R(12,32,76,10)+P('M36 32 V25 H64 V32Z',SHADE)+L('M42 24 Q46 15 50 24 Q54 15 58 24 M50 20 V10',3.4)),
    "AT": ("sala", ("#D2242A", "#FFFFFF", "#D2242A"),
           P('M0 100 L30 30 L46 58 L64 18 L100 100Z',SHADE)+P('M30 30 L21 51 L29 47 L34 53 L39 46Z M64 18 L54 43 L62 38 L68 46 L75 42Z','#FFFFFF')+R(18,76,22,24)+P('M14 78 L29 64 L44 78Z',ROOF)+R(40,58,11,42)+P('M38 60 L45.500 34 L53 60Z',ROOF)+L('M45.500 34 V26 M42 29 H49',2.2,ROOF)),
    "CH": ("gaemse", ("#D2242A", "#FFFFFF", "#D2242A"),
           P('M0 100 L26 66 L40 44 Q46 14 56 10 Q60 30 74 54 L100 100Z',SHADE)+P('M40 44 Q46 14 56 10 Q60 30 70 48 L62 44 L57 54 L50 42 L44 52Z','#FFFFFF')+R(8,80,34,20)+P('M2 82 L25 62 L48 82Z',ROOF)+R(21,86,8,14,ROOF)),
    "FR": ("flamingo", ("#2A4BA0", "#FFFFFF", "#D2242A"),
           P('M48 4 H52 V16 L56 46 L62 70 L76 100 H62 Q58 84 50 84 Q42 84 38 100 H24 L38 70 L44 46 L48 16Z',SHADE)+R(38,44,24,5)+R(31,68,38,5)),
    "IT": ("wolf", ("#23905A", "#FFFFFF", "#D2242A"),
           G('rotate(7 46 100)',R(30,14,32,86)+''.join(R(27,y,38,3.5,SHADE) for y in (26,40,54,68,82))+''.join(P(f'M{x} {y+12} V{y+6} Q{x+2.5} {y+2} {x+5} {y+6} V{y+12}Z',SHADE) for y in (28,42,56,70,84) for x in (33,43.5,54))+R(34,6,24,9,SHADE))),
    "ES": ("luchs", ("#C8202F", "#FFC61A", "#C8202F"),
           ''.join(P(f'M{x} 100 V{y+30} Q{x+1} {y+8} {x+7} {y} Q{x+13} {y+8} {x+14} {y+30} V100Z',c) for x,y,c in ((16,30,SHADE),(66,30,SHADE),(32,12,WALL),(50,12,WALL)))+''.join(C(x,y,3.4,'#E0A313') for x,y in ((23,29),(39,11),(57,11),(73,29)))+''.join(R(x,y,3,9,SHADE) for x in (37.5,55.5) for y in (34,50))+R(10,72,76,28)+P('M40 100 V88 Q48 76 56 88 V100Z',SHADE)+P('M18 100 V90 Q23 82 28 90 V100Z M68 100 V90 Q73 82 78 90 V100Z',SHADE)),
    "GR": ("schildi", ("#1F6CC0", "#FFFFFF", "#1F6CC0"),
           R(2,94,96,6,SHADE)+R(7,89,86,5)+''.join(R(x,54,8,35)+R(x+5.5,54,2.5,35,SHADE) for x in (11,27,43,59,75))+R(7,46,86,8,SHADE)+P('M4 46 L50 24 L96 46Z')+P('M26 42 L50 30 L74 42Z',SHADE)),
    "NL": ("ente", ("#B3202C", "#FFFFFF", "#23489A"),
           P('M36 100 L42 46 H60 L66 100Z')+P('M40 46 Q51 28 62 46Z',ROOF)+R(46,82,10,18,SHADE)+R(30,72,42,4,SHADE)+G('rotate(24 51 44)',L('M51 4 V84 M11 44 H91',3.2)+P('M53 6 H63 V34 H53Z M61 46 H89 V56 H61Z M49 82 H39 V54 H49Z M41 42 H13 V32 H41Z',WHITE)+L('M53 6 H63 V34 H53 M61 46 H89 V56 H61 M49 82 H39 V54 H49 M41 42 H13 V32 H41',1.6))+C(51,44,4,SHADE)),
    "DK": ("seehund", ("#C8202F", "#FFFFFF", "#C8202F"),
           P('M34 100 L39 34 H61 L66 100Z',WHITE)+P('M38 48 L62 48 L63.300 64 H36.700Z M35.500 80 H64.500 L66 100 H34Z','#B8392B')+R(34,30,32,5,SHADE)+R(41,16,18,14,'#FFD45C')+P('M37 17 L50 5 L63 17Z',SHADE)+P('M0 100 Q20 86 50 93 Q80 86 100 100Z',SHADE)),
    "NO": ("papagei", ("#C8202F", "#FFFFFF", "#23489A"),
           P('M0 100 V34 L14 18 L40 62 L52 100Z',SHADE)+P('M100 100 V22 L86 8 L62 54 L46 100Z',WALL)+P('M14 18 L6 27 L10 32 L16 28 L22 32Z M86 8 L76 27 L84 24 L90 31 L97 20Z','#FFFFFF')+P('M30 100 Q50 84 70 100Z','#FFFFFF')),
    "SE": ("elch", ("#1F6CC0", "#FFC61A", "#1F6CC0"),
           R(14,56,62,44,'#A6332B')+P('M6 60 L45 28 L84 60Z',SHADE)+R(58,26,9,18,SHADE)+''.join(R(x,68,13,14,WHITE)+L(f'M{x+6.5} 68 V82 M{x} 75 H{x+13}',1.5) for x in (20,56))+R(38,70,13,30,WHITE)+L('M14 56 V100 M76 56 V100',3.5,WHITE)),
    "GB": ("rotk", ("#23489A", "#FFFFFF", "#C8202F"),
           R(36,30,28,70)+R(33,26,34,5,SHADE)+R(33,54,34,4,SHADE)+P('M36 26 L50 0 L64 26Z',SHADE)+C(50,42,9.5,WHITE)+L('M50 42 V36 M50 42 L54 44',2,INK)+''.join(R(x,62,4,34,SHADE) for x in (40,48,56))+R(0,78,36,22)+''.join(P(f'M{x} 78 L{x+4} 68 L{x+8} 78Z',SHADE) for x in (0,14,27))+''.join(R(x,84,5,10,SHADE) for x in (5,15,25))),
    "KE": ("elefant", ("#14211B", "#C8202F", "#23804A"),
           L('M48 100 Q50 78 46 62 M48 74 L28 50 M48 70 L70 48',5.5)+P('M2 50 Q12 32 40 32 Q48 24 66 28 Q96 30 98 46 Q70 54 50 48 Q26 56 2 50Z','#6E8F3C')+P('M20 38 Q40 20 72 32 Q60 40 20 38Z','#87A94E')),
    "XX": ("pfote", None,
           C(50,58,38,'#CDE7EE')+P('M22 34 Q36 20 50 26 Q54 36 42 42 Q44 54 34 56 Q20 50 22 34Z M56 42 Q74 30 84 48 Q86 66 74 80 Q64 76 66 62 Q54 58 56 42Z M36 70 Q48 64 50 76 Q46 90 40 92 Q32 82 36 70Z','#6FA36B')+L('M50 20 A38 38 0 1 1 49.9 20Z', 4)),
}

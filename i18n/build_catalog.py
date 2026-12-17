import json
P='/workspace/promptsvideo/'
old=json.load(open(P+'app/src/main/assets/plantillas.json'))
en=json.load(open(P+'i18n/en_all.json'))
es={}
for n in (1,2,3): es.update(json.load(open(P+'i18n/es_part%d.json'%n)))
CATS=[('rostro','Rostro y cabeza'),('cuerpo','Cuerpo completo y giros'),('expresiones','Expresiones y gestos'),
 ('editorial','Fotos editoriales y estudio'),('parejas','Imagen de parejas'),('corregir','Corregir rostro, cuerpo y ropa'),
 ('nitidez','Mejorar nitidez y realismo'),('negativos','Prompts negativos (qué evitar)'),('guia','Hojas combinadas y guía')]
# id: (cat, order, title, why, meta)
M={
'face':('rostro',1,'Hoja de rostro 4×3 (12 ángulos)','Fija la cara de la persona en 12 ángulos de cabeza y hombros. Es la primera hoja que conviene generar.','#1 del ranking · 22 puntos'),
'rec_V01':('rostro',2,'Rostro con identidad exacta (V01)','Otra versión de la hoja de rostro, con un bloqueo de identidad muy detallado.','Recopilación'),
'head':('rostro',3,'Giro de cabeza vertical 9:16 (6 paneles)','Muestra la cabeza de frente, tres cuartos, perfiles y nuca en formato de celular.','Complemento'),
'rec_B01_Giro_de_Cabeza':('rostro',4,'Giro de cabeza horizontal (B01)','Gira la cabeza en varios ángulos en una hoja horizontal, para tener todos los lados del rostro.','Recopilación'),
'spec_rostro':('rostro',5,'Bloque corto: hoja de rostro (Claude)','Bloque de 12 paneles de rostro para pegar en la plantilla reutilizable de Claude.','Bloque para «SHEET SPEC»'),
'body':('cuerpo',1,'Giro de cuerpo completo 9:16 (6 paneles)','Fija físico, silueta y ropa de frente, de lado y de espalda, con figuras grandes.','#2 del ranking · 16 puntos'),
'v02':('cuerpo',2,'Hoja de cuerpo 4×3 (12 paneles)','Ocho ángulos de giro y cuatro poses de cuerpo completo, con bloqueo de cara, cuerpo y ropa.','Complemento'),
'rec_B02_Giro_Corporal_9x16':('cuerpo',3,'Giro corporal vertical 9:16 (B02)','Variante vertical del giro de cuerpo completo para ver la persona por todos lados.','Recopilación'),
'rec_B03_Hoja_Heroe_9x16':('cuerpo',4,'Hoja héroe vertical 9:16 (B03)','Una figura principal grande de cuerpo completo con vistas de apoyo, en formato vertical.','Recopilación'),
'claude_360_bloque':('cuerpo',5,'Bloque corto: giro 360° (Claude)','Describe un giro completo de 360° en 8 paneles, cada 45°. Se pega en la plantilla de Claude.','Bloque para «SHEET SPEC»'),
'spec_cuerpo':('cuerpo',6,'Bloque corto: cuerpo 9:16 (Claude)','Bloque de 6 paneles de cuerpo completo para pegar en la plantilla reutilizable de Claude.','Bloque para «SHEET SPEC»'),
'expr':('expresiones',1,'Hoja de expresiones 4×3 (12 gestos)','La misma cara con 12 expresiones distintas, sin que cambie la identidad.','#4 del ranking · 14 puntos'),
'spec_expresiones':('expresiones',2,'Bloque corto: expresiones (Claude)','Lista de 12 expresiones para pegar en la plantilla reutilizable de Claude.','Bloque para «SHEET SPEC»'),
'edit':('editorial',1,'Hoja editorial combinada 16:9','Hoja de presentación final con cuerpo, medio cuerpo y detalles de ropa. Úsala al final.','#5 del ranking · 8 puntos'),
'rec_B05_Hoja_Editorial_12':('editorial',2,'Hoja editorial de 12 paneles (B05)','Doce fotos de estudio tipo catálogo de la misma persona con la misma ropa.','Recopilación'),
'rec_B04_Hoja_Giro_Retrato':('editorial',3,'Hoja de retrato con giro (B04)','Retratos de estudio en varios ángulos, con iluminación de sesión de fotos.','Recopilación'),
'mix1':('corregir',1,'Corregir todo junto: rostro, cuerpo y ropa','Se usa sobre una foto o una hoja ya generada para dejar la cara, el físico y la ropa iguales al original.','Mejora'),
'mix2':('corregir',2,'Corregir solo el rostro','Devuelve la cara a la identidad original cuando salió parecida pero no igual.','Mejora'),
'mix3':('corregir',3,'Corregir el físico y la silueta','Recupera la contextura y proporciones reales cuando el cuerpo salió cambiado.','Mejora'),
'mix4':('corregir',4,'Corregir la textura de la ropa','Mejora tela, costuras y colores de la ropa sin cambiar el diseño.','Mejora'),
'mix5':('corregir',5,'Corrección corta para Gemini, ChatGPT o Grok','Versión breve para pegar junto a la foto adjunta en herramientas sin campo negativo.','Mejora'),
'nit1':('nitidez',1,'Nitidez completa sin cambiar la cara (ChatGPT)','Aclara la imagen rasgo por rasgo y prohíbe cambiar la identidad. Ideal para fotos borrosas.','Nitidez'),
'nit2':('nitidez',2,'Nitidez práctica (Claude)','Corto, sirve en casi cualquier herramienta y trae su prompt negativo.','Nitidez'),
'nit3':('nitidez',3,'Tu prompt de nitidez (historial)','El que ya usaste con tus fotos: mejora la calidad sin tocar cara, cuerpo ni encuadre.','Nitidez'),
'neg':('negativos',1,'Negativo general para hojas de identidad','Lista de lo que debe evitar el generador: otra cara, piel plástica, ropa cambiada, texto, etc.','Para herramientas con campo negativo'),
'master':('guia',1,'Prompt maestro: video → juego completo de hojas','Define identidad, cuerpo y ropa para las 5 hojas (rostro, cuerpo, combinada, 360° y expresiones).','#3 del ranking · 15 puntos'),
'v03':('guia',2,'Hoja combinada 4×3: cuerpo + rostro','Ocho paneles de cuerpo completo y cuatro primeros planos de la cara en la misma hoja.','Complemento'),
'grok12':('guia',3,'Hoja única rostro + cuerpo 4×3 (Grok)','Seis vistas de cara y seis de cuerpo completo en una sola hoja de 12 paneles.','Prompt recomendado por Grok'),
'meta_opciones':('guia',4,'Hoja a elegir: rostro, cuerpo o expresiones (Meta AI)','Un solo prompt con tres opciones; borras las que no uses y generas una hoja a la vez.','Prompt recomendado por Meta AI'),
'claude_reutilizable':('guia',5,'Plantilla reutilizable de Claude','Base con bloqueos de identidad, cuerpo y ropa; en «SHEET SPEC» pegas uno de los bloques cortos.','Prompt propio de Claude'),
'spec_combinada':('guia',6,'Bloque corto: hoja combinada (Claude)','Bloque de 8 paneles de cuerpo + 4 de rostro para pegar en la plantilla de Claude.','Bloque para «SHEET SPEC»'),
}
COUPLE_ID_EN=("PERSON A IDENTITY LOCK: Person A must be exactly the person in reference set A (first sheet or photos): same face shape, eyes, eyebrows, nose, lips, ears, skin tone and texture, marks, hairline, hairstyle, hair color and length, age, height and build.\n"
 "PERSON B IDENTITY LOCK: Person B must be exactly the person in reference set B (second sheet or photos): same face shape, eyes, eyebrows, nose, lips, ears, skin tone and texture, marks, hairline, hairstyle, hair color and length, age, height and build.\n"
 "SEPARATION: two clearly different people. Never blend, average or swap faces, skin tone, hair or body between Person A and Person B. Keep their real height difference.")
COUPLE_ID_ES=("BLOQUEO DE IDENTIDAD PERSONA A: la Persona A debe ser exactamente la persona del juego de referencias A (primera hoja o fotos): misma forma de cara, ojos, cejas, nariz, labios, orejas, tono y textura de piel, marcas, nacimiento del pelo, peinado, color y largo del pelo, edad, estatura y contextura.\n"
 "BLOQUEO DE IDENTIDAD PERSONA B: la Persona B debe ser exactamente la persona del juego de referencias B (segunda hoja o fotos): misma forma de cara, ojos, cejas, nariz, labios, orejas, tono y textura de piel, marcas, nacimiento del pelo, peinado, color y largo del pelo, edad, estatura y contextura.\n"
 "SEPARACIÓN: dos personas claramente distintas. Nunca mezcles, promedies ni intercambies caras, tono de piel, pelo o cuerpo entre la Persona A y la Persona B. Mantén su diferencia de estatura real.")
CL_EN="CLOTHING LOCK: each person wears exactly their own outfit from their own references (garments, colors, prints, fabric, fit, shoes, accessories). Do not swap or redesign clothes."
CL_ES="BLOQUEO DE ROPA: cada persona lleva exactamente su propia ropa de sus propias referencias (prendas, colores, estampados, tela, calce, zapatos, accesorios). No intercambies ni rediseñes la ropa."
NT_EN="Photorealistic, natural skin texture, sharp detail. No text, labels, logos or watermarks."
NT_ES="Fotorrealista, textura de piel natural, detalle nítido. Sin texto, etiquetas, logos ni marcas de agua."
def couple(scene_en, scene_es):
    return ("Create ONE single photorealistic image of TWO different real people together: Person A from reference set A and Person B from reference set B. Do NOT create new people.\n"+scene_en+"\n\n"+COUPLE_ID_EN+"\n"+CL_EN+"\n\nFriendly, natural, non-sexualized everyday body language, both fully and normally dressed.\n"+NT_EN,
            "Crea UNA sola imagen fotorrealista de DOS personas reales distintas juntas: la Persona A del juego de referencias A y la Persona B del juego de referencias B. NO crees personas nuevas.\n"+scene_es+"\n\n"+COUPLE_ID_ES+"\n"+CL_ES+"\n\nLenguaje corporal cotidiano, amistoso, natural y no sexualizado, ambos vestidos de forma normal y completa.\n"+NT_ES)
CNEG_EN="merged faces, blended features, face swap, same face on both people, look-alike people, identity drift, extra person, missing person, beautified, airbrushed, plastic skin, deformed hands, extra fingers, sexualized pose, revealing clothing, cartoon, 3D render, blurry, text, watermark, logo"
CNEG_ES="caras fusionadas, rasgos mezclados, cambio de cara, misma cara en ambas personas, personas parecidas, deriva de identidad, persona extra, persona faltante, embellecido, retocado con aerógrafo, piel plástica, manos deformes, dedos extra, pose sexualizada, ropa reveladora, caricatura, render 3D, borroso, texto, marca de agua, logo"
COUPLES=[
('pareja_retrato',1,'Retrato de pareja (medio cuerpo)','Retrato de dos personas de la cintura hacia arriba, cada una con su propia cara y ropa.',
 "FORMAT: vertical 4:5 (high resolution). FRAMING: waist-up portrait, both people side by side, both faces fully visible and same size, looking at the camera with soft natural smiles. SETTING: plain light-gray studio backdrop. LIGHTING: soft even studio light, 85mm look, shallow depth of field.",
 "FORMATO: vertical 4:5 (alta resolución). ENCUADRE: retrato de la cintura hacia arriba, las dos personas lado a lado, ambas caras completamente visibles y del mismo tamaño, mirando a la cámara con sonrisas suaves y naturales. FONDO: fondo de estudio gris claro liso. LUZ: luz de estudio suave y pareja, aspecto 85mm, poca profundidad de campo."),
('pareja_exterior',2,'Pareja casual al aire libre','Foto cotidiana de las dos personas caminando o conversando en un parque o calle.',
 "FORMAT: horizontal 3:2 (high resolution). FRAMING: full body to knees, both people walking side by side or chatting, relaxed everyday moment. SETTING: city park or quiet street during the day. LIGHTING: natural daylight, soft shadows, true colors.",
 "FORMATO: horizontal 3:2 (alta resolución). ENCUADRE: cuerpo completo hasta las rodillas, las dos personas caminando lado a lado o conversando, momento cotidiano y relajado. LUGAR: parque de la ciudad o calle tranquila de día. LUZ: luz natural de día, sombras suaves, colores reales."),
('pareja_editorial',3,'Pareja en estudio editorial','Foto de estudio tipo revista con las dos personas de pie, poses neutras y elegantes.',
 "FORMAT: vertical 4:5 (high resolution). FRAMING: full body, both people standing side by side with relaxed confident poses, feet visible. SETTING: seamless warm-gray studio backdrop. LIGHTING: soft key light with gentle fill, clean editorial look.",
 "FORMATO: vertical 4:5 (alta resolución). ENCUADRE: cuerpo completo, las dos personas de pie lado a lado con poses relajadas y seguras, pies visibles. FONDO: fondo de estudio gris cálido sin costuras. LUZ: luz principal suave con relleno ligero, estilo editorial limpio."),
('pareja_cinematica',4,'Pareja cinematográfica espontánea','Escena tipo película: las dos personas en un momento natural, sin posar.',
 "FORMAT: horizontal 16:9 (3840x2160). FRAMING: medium shot, candid moment, both people laughing or talking naturally, both faces recognizable. SETTING: city street at golden hour. LIGHTING: warm golden-hour light, cinematic color grading, 35mm film look.",
 "FORMATO: horizontal 16:9 (3840x2160). ENCUADRE: plano medio, momento espontáneo, las dos personas riendo o conversando con naturalidad, ambas caras reconocibles. LUGAR: calle de la ciudad a la hora dorada. LUZ: luz cálida de hora dorada, corrección de color cinematográfica, aspecto de película 35mm."),
('pareja_hoja',5,'Hoja de referencia de pareja 4×3','Hoja de 12 paneles con las dos personas juntas en varios ángulos, sin mezclar caras.',
 "FORMAT: landscape 4:3 (high resolution), clean 4x3 grid of 12 equal panels with thin white gutters. PANELS: 1-4 both people full body (front, three-quarter left, three-quarter right, back); 5-8 both people waist-up (front, smiling, looking at each other, side view); 9-10 Person A head-and-shoulders (front, three-quarter); 11-12 Person B head-and-shoulders (front, three-quarter). Pure white seamless background #FFFFFF, soft even studio light.",
 "FORMATO: horizontal 4:3 (alta resolución), cuadrícula limpia 4x3 de 12 paneles iguales con separadores blancos finos. PANELES: 1-4 ambas personas de cuerpo completo (frente, tres cuartos izquierda, tres cuartos derecha, espalda); 5-8 ambas de la cintura hacia arriba (frente, sonriendo, mirándose, de lado); 9-10 Persona A cabeza y hombros (frente, tres cuartos); 11-12 Persona B cabeza y hombros (frente, tres cuartos). Fondo blanco puro sin costuras #FFFFFF, luz de estudio suave y pareja."),
]
prompts=[]
for k,(cat,order,title,why,meta) in M.items():
    e=es[k]
    prompts.append(dict(id=k,cat=cat,order=order,title=title,why=why,meta=meta,textEn=en[k]['text'],textEs=e['textEs'],negEn=en[k]['neg'],negEs=e.get('negEs','')))
for (k,order,title,why,sen,ses) in COUPLES:
    te,ts=couple(sen,ses)
    prompts.append(dict(id=k,cat='parejas',order=order,title=title,why=why,meta='Pareja · 2 personas',textEn=te,textEs=ts,negEn=CNEG_EN,negEs=CNEG_ES))
prompts.append(dict(id='pareja_neg',cat='negativos',order=2,title='Negativo para imágenes de pareja',why='Evita que se mezclen las caras de las dos personas, que aparezca una persona extra o poses inapropiadas.',meta='Para herramientas con campo negativo',textEn=CNEG_EN,textEs=CNEG_ES,negEn='',negEs=''))
assert set(M)==set(en), set(en)^set(M)
out=dict(version=2,categories=[dict(key=a,label=b) for a,b in CATS],prompts=prompts,specs=old['specs'])
json.dump(out,open(P+'app/src/main/assets/plantillas.json','w'),ensure_ascii=False,indent=1)
from collections import Counter
print(len(prompts),Counter(p['cat'] for p in prompts))

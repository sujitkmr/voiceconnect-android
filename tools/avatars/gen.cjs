const path = require('path');
const base = process.argv[2];
const { createAvatar } = require(path.join(base, 'node_modules/@dicebear/core'));
const { avataaars } = require(path.join(base, 'node_modules/@dicebear/collection'));
const { Resvg } = require(path.join(base, 'node_modules/@resvg/resvg-js'));
const sharp = require(path.join(base, 'node_modules/sharp'));
const fs = require('fs');
const out = process.argv[3]; fs.mkdirSync(out, { recursive: true });
const common = { radius: 50, eyes: ['happy'], mouth: ['smile'], eyebrows: ['defaultNatural'], accessoriesProbability: 0, clothing: ['shirtVNeck','shirtScoopNeck','blazerAndShirt','hoodie','collarAndSweater','shirtCrewNeck'] };
const F = [
  ['f1','straight01','2c1b18','d08b5b','ffd5dc','ff488e','shirtScoopNeck'],
  ['f2','longButNotTooLong','4a312c','edb98a','c0aede','a7ffc4','shirtVNeck'],
  ['f3','bun','2c1b18','ae5d29','ffdfbf','ff5c5c','collarAndSweater'],
  ['f4','curvy','724133','d08b5b','b6e3f4','65c9ff','blazerAndShirt'],
  ['f5','bob','2c1b18','edb98a','ffd5dc','ffafb9','shirtScoopNeck'],
  ['f6','miaWallace','2c1b18','d08b5b','d1d4f9','5199e4','shirtVNeck'],
  ['f7','curly','4a312c','ae5d29','c0aede','ffffb1','hoodie'],
  ['f8','straightAndStrand','a55728','edb98a','ffdfbf','b1e2ff','shirtCrewNeck'],
];
const M = [
  ['m1','shortFlat','2c1b18','d08b5b','b6e3f4','262e33','shirtCrewNeck', 0],
  ['m2','shortWaved','2c1b18','edb98a','c0aede','5199e4','blazerAndShirt', 0],
  ['m3','theCaesarAndSidePart','4a312c','ae5d29','d1d4f9','3c4f5c','hoodie', 1],
  ['m4','shortCurly','2c1b18','d08b5b','ffdfbf','25557c','shirtVNeck', 0],
  ['m5','sides','2c1b18','edb98a','b6e3f4','929598','collarAndSweater', 1],
  ['m6','shortRound','724133','d08b5b','ffd5dc','65c9ff','shirtCrewNeck', 0],
  ['m7','dreads01','2c1b18','ae5d29','c0aede','ff5c5c','hoodie', 0],
  ['m8','theCaesar','2c1b18','edb98a','d1d4f9','a7ffc4','shirtScoopNeck', 1],
];
async function render(id, opts) {
  const svg = createAvatar(avataaars, { ...common, ...opts, seed: id }).toString();
  const png = new Resvg(svg, { fitTo: { mode: 'width', value: 256 } }).render().asPng();
  await sharp(png).webp({ quality: 82 }).toFile(path.join(out, `avatar_${id}.webp`));
}
(async () => {
  for (const [id, top, hair, skin, bg, cloth, clothing] of F)
    await render(id, { top: [top], hairColor: [hair], skinColor: [skin], backgroundColor: [bg], clothesColor: [cloth], clothing: [clothing], facialHairProbability: 0 });
  for (const [id, top, hair, skin, bg, cloth, clothing, beard] of M)
    await render(id, { top: [top], hairColor: [hair], skinColor: [skin], backgroundColor: [bg], clothesColor: [cloth], clothing: [clothing], facialHair: ['beardLight'], facialHairColor: [hair], facialHairProbability: beard ? 100 : 0 });
  console.log('ok');
})().catch(e => { console.error(e); process.exit(1); });

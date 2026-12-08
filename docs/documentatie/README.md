# Documentația proiectului (LaTeX)

Structura urmează modelul „Template documentație proiect IS 2026”.

## Compilare

- **Overleaf** (cel mai simplu): New Project → Upload Project → arhiva ZIP cu tot folderul `documentatie/`. Compilatorul: pdfLaTeX. Fișierul principal: `main.tex`.
- **Local** (MiKTeX sau TeX Live): `pdflatex main.tex` de două ori (a doua oară pentru cuprins), sau `latexmk -pdf main.tex`.

## Ce se modifică unde

| Ce | Unde |
|---|---|
| numele studenților, grupa, linkul GitHub | începutul lui `main.tex` (`\studentA`, `\studentB`, `\studentC`, `\grupa`) |
| textul unui capitol | `capitole/NN-*.tex` |
| o diagramă UML | `diagrame/*.tex` (TikZ, text simplu) |
| culorile și stilul tuturor diagramelor | `diagrame/stiluri.tex` |

Diagramele se micșorează singure ca să încapă în pagină (comanda `\diagrama` din `main.tex`).

În blocurile de cod (`lstlisting`) nu folosiți diacritice: pdfLaTeX dă eroare.

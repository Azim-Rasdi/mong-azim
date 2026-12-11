# Third-party code

## Mi body composition formulas

`core/src/main/kotlin/app/timbang/core/BodyComposition.kt` is a Kotlin port of
`src/Xiaomi_Scale_Body_Metrics.py` from https://github.com/lolouk44/xiaomi_mi_scale.

MIT License — Copyright (c) 2020 lolouk44

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## Skeletal muscle formula

Muscle % uses the published bioimpedance equation of Janssen I, Heymsfield SB,
Baumgartner RN, Ross R. *Estimation of skeletal muscle mass by bioelectrical
impedance analysis.* J Appl Physiol 89:465–471 (2000), written here from the paper:
muscle kg = 0.401 × height² ÷ impedance + 3.825 × (male = 1) − 0.071 × age + 5.102.

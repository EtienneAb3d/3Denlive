#!/usr/bin/env python3
"""Tokens of what the assistant model reads (the tokenizer of Qwen3-VL), to choose the formats of the prompts.

  tokens.py FILE...        chars and tokens of each file (the dumps of PromptDump, a text, a project XML)
  tokens.py --log LOG      the last request of the executor in an Assistant.log (log/Assistant.log, log/e2e/<id>.Assistant.log):
                           tokens of each part of its system prompt and of its user prompt

Run it with the Python of the shared environment (transformers):
  ~/3Denlive/Models/Python/wan-env/bin/python tools/assistant_bench/tokens.py ...
PromptDump (tools/assistant_bench/src/.../PromptDump.java) writes the STATE and the controls of the real application.
Measured (4B model): the controls as TSV (AssistantFormat.controls) 42 % of the tokens of the old lines `c1 button "" icon=x
key=K help="..."` (a JSON object per control: 108 %); the XML of a project as name{ key=value } 56 %.
"""
import re, sys, os

MODEL = os.path.expanduser('~/3Denlive/Models/Qwen3-VL-4B-Instruct')

def tokenizer():
    from transformers import AutoTokenizer
    return AutoTokenizer.from_pretrained(MODEL)

def main(argv):
    tok = tokenizer()
    n = lambda s: len(tok.encode(s))
    if len(argv) >= 2 and argv[0] == '--log':
        log = open(argv[1]).read()
        reqs = [r for r in re.findall(r'--- SYSTEM \(\d+ characters\)\n(.*?)\n--- USER\n(.*?)\n--- IMAGE', log, re.S)
                if 'You carry out ONE task' in r[0]]
        if not reqs:
            print('no request of the executor in', argv[1]); return 1
        sysp, user = reqs[-1]
        print('SYSTEM %6d chars %5d tokens (the same at each turn: cached)' % (len(sysp), n(sysp)))
        for p in re.split(r'\n(?=THE APPLICATION|TOOLS:)', sysp):
            print('   %-30r %5d chars %5d tokens' % (p[:28], len(p), n(p)))
        print('USER   %6d chars %5d tokens' % (len(user), n(user)))
        for s in re.split(r'\n(?=TASK:|SCREEN:|NOT ASKED|STATE:|CONTROLS:|STEPS DONE:|Your line)', '\n' + user):
            if s.strip():
                print('   %-30r %5d chars %5d tokens' % (s.strip()[:28], len(s), n(s)))
        return 0
    for f in argv:
        t = open(f).read()
        print('%-40s %7d chars %6d tokens' % (os.path.basename(f), len(t), n(t)))
    return 0

if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))

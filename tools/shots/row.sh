#!/bin/bash
# row out height img... : images side by side, any sizes
o=$1; h=$2; shift 2; a=(); f=""; l=""; n=0
for x in "$@"; do a+=(-i "$x.png"); f+="[${n}]scale=-2:${h}[a${n}];"; l+="[a${n}]"; n=$((n+1)); done
ffmpeg -y -loglevel error "${a[@]}" -filter_complex "${f}${l}hstack=${n}" "$o.png"

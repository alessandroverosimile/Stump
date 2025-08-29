#import codecs
import jinja2
import os
import numpy as np
import sys
import shutil
import math

fsloader = jinja2.FileSystemLoader(r'./')
env = jinja2.Environment(loader=fsloader)

curdir = os.curdir

# Constan values for all configurations
n_attr = 7
n_classes = 3
n_paths = 6
early_termination = 0 # Set to 0 to skip early termination, 1 to enable it
frq = 166

max_depths  = [10]
n_trees     = [55]
set_of_pes  = [11]

# Generate couples of (n_trees, max_depth, n_attr, n_classes, n_paths, width, set_of_pes)
# to feed to the synthesis script
couples = []
for i in range(len(max_depths)):
    n_depths = 5
    width = 32*n_attr + (n_depths + n_classes)*16+48
    while width%32 != 0:
        width += 8
    couples.append((n_trees[i], max_depths[i], n_attr, n_classes, n_paths, width, set_of_pes[i]))
print("Couples of parameters to synthesize:", couples)

# Synthesize each configuration
for i,couple in enumerate(couples):
    n_trees = couple[0]
    max_depth = couple[1]
    min_depth = max_depth - 4
    n_depths = max_depth - min_depth + 1

    while(n_trees%n_depths != 0):
        n_trees += 1

    # if((max_depth > 5 and n_trees > 225) or (max_depth > 7 and n_trees > 30)):
    #     print("Exection with " + str(max_depth) + " depth, " + str(n_trees) + " estimators and " + str(frq) + "MHz frequency skipped")
    #     continue
    
    n_attr = couple[2]
    n_classes = couple[3]
    n_paths = couple[4]
    width = couple[5]
    set_of_pes = couple[6]

    cmd = f"python3 generate_best_equal_apriori_paths_architecture.py --n-trees {n_trees} --max-depth {max_depth} --min-depth {min_depth} --n-attr {n_attr} --n-classes {n_classes} --n-paths {n_paths} --width {width} --frq {frq} --sets-of-pes {set_of_pes}"

    success = os.system(cmd)

    if(success > 0):
        print("run failed")
        sys.exit(-10)

    print(f"Execution of synthesis {i} completed")
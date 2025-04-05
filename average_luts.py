#
# Script to get the average LUT count per PE from the utilization report
#

import re

# file_path = '../MoyogiComment/Deploys/DeployParametricDepth5Trees75Frq166Paths4Attr5/utilization_report.txt'
file_path = './Deploys/DeployParametricDepth5Trees75Frq166Paths4Attr5/utilization_report.txt'

luts = []
with open(file_path, 'r') as file:
    for line_number, line in enumerate(file, start=1):
        # Select only lines that refer to PEs
        if "pes_" in line:
            pattern = r'\|\s*(.*?) \|'
            columns = re.findall(pattern, line)

            # Select the third column of the table
            if len(columns) >= 3:
                luts.append(int(columns[1]))

# Average
av = 0
for l in luts:
    av += l
av /= len(luts)

print("Average LUTs per PE: " + str(av))
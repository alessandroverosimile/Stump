open_project ./block_diagram/block_diagram.xpr
open_bd_design {./block_diagram/block_diagram.srcs/sources_1/bd/design_2/design_2.bd}

launch_runs synth_1 -jobs 20
wait_on_run synth_1
launch_runs impl_1 -to_step write_bitstream -jobs 20
wait_on_run impl_1
open_run impl_1
report_utilization -hierarchical -file ./block_diagram/block_diagram.gen/utilization_report.txt
report_timing -file ./block_diagram/block_diagram.gen/timing_report.txt

# Cleare the contents of bram_info.txt
set fp_w [open "./bram_info.txt" "w"]
puts $fp_w ""

set fp_a [open "./bram_info.txt" "a"]

puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_10/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_11/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_12/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_13/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_14/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_15/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_16/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_17/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_18/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_19/bram_1/mem_reg_bram_0]]


puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_10_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_11_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_12_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_13_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_14_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_15_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_16_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_17_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_18_1/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_19_1/bram_1/mem_reg_bram_0]]


puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_10_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_11_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_12_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_13_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_14_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_15_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_16_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_17_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_18_2/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_19_2/bram_1/mem_reg_bram_0]]


puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_10_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_11_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_12_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_13_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_14_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_15_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_16_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_17_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_18_3/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_19_3/bram_1/mem_reg_bram_0]]


puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_10_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_11_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_12_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_13_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_14_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_15_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_16_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_17_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_18_4/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_19_4/bram_1/mem_reg_bram_0]]


puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_0_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_1_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_2_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_3_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_4_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_5_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_6_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_7_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_8_5/bram_1/mem_reg_bram_0]]
puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_9_5/bram_1/mem_reg_bram_0]]


# for {set i 0} {$i < } {incr i} {
#     puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}/bram_1/mem_reg_bram_0]]
# }
# puts $fp_a ""
# 
# for {set j 1} {$j < 6} {incr j} {
#     for {set i 0} {$i < } {incr i} {
#         puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}_${j}/bram_1/mem_reg_bram_0]]
#     }
#     puts $fp_a ""
# }

exit
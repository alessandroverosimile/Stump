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
for {set i 0} {$i < 9} {incr i} {
    puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}/bram_1/mem_reg_bram_0]]
    puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}/bram_1/mem_reg_bram_1]]
}
puts $fp_a ""

for {set j 1} {$j < 4} {incr j} {
    for {set i 0} {$i < 9} {incr i} {
        puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}_${j}/bram_1/mem_reg_bram_0]]
        puts $fp_a [get_property LOC [get_cells design_2_i/TreePEsWrapper_0/inst/brams_${i}_${j}/bram_1/mem_reg_bram_1]]
    }
    puts $fp_a ""
}

exit
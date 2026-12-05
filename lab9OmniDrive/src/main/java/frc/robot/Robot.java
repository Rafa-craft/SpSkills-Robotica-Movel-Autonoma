/*----------------------------------------------------------------------------*/
/* Copyright (c) 2017-2019 FIRST. All Rights Reserved.                        */
/*----------------------------------------------------------------------------*/

package frc.robot;

import com.studica.frc.MockDS;

import edu.wpi.first.wpilibj.TimedRobot;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.CommandScheduler;
import frc.robot.subsystems.ControlPanelSubsystem;

public class Robot extends TimedRobot {

    private MockDS ds;
    // Flag usada pelo exemplo oficial da Studica para não repetir enable/disable.
   
 
    private Command m_autonomousCommand;
    private RobotContainer m_robotContainer;

    @Override
    public void robotInit() {
        m_robotContainer = new RobotContainer();

        // Estado inicial: robô desabilitado.
        ds = new MockDS();

        // Evita habilitar caso START já esteja pressionado ao iniciar o código.
        
    }

    
@Override
public void robotPeriodic() {

    if(m_robotContainer.controlPanelSubsystem.getEStop())
    {
        ds.disable();
            
        
    }else{
        ds.enable();
            
    }

   /*  emergencyPressed =
        !m_robotContainer.controlPanelSubsystem.getEStop();

    startPressed =
        m_robotContainer.controlPanelSubsystem.getStartButton();
    // Lê os botões

    // A emergência sempre tem prioridade
    if (m_robotContainer.controlPanelSubsystem.getEStop() && active) {

            ds.disable();
            
            active = false;
            
            m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
            m_robotContainer.controlPanelSubsystem.setLedRunning(active);
            // Interrompe os comandos em execução
            CommandScheduler.getInstance().cancelAll();
            
            
        } else if (m_robotContainer.controlPanelSubsystem.getStartButton() && !active) {
            
            ds.enable();;
            
            active = true;
            
            
            m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
            m_robotContainer.controlPanelSubsystem.setLedRunning(active);
        }
        m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
        m_robotContainer.controlPanelSubsystem.setLedRunning(active); */

    // Executa o Command Scheduler
    CommandScheduler.getInstance().run();
}


    @Override
    public void disabledInit() {

    
    
    CommandScheduler.getInstance().cancelAll();
    //m_robotContainer.controlPanelSubsystem.setLedStopped(!active);
    
    
    
    }
    @Override
    public void disabledPeriodic() {
        //CommandScheduler.getInstance().getSubsystem(new ControlPanelSubsystem());
       
    }

    @Override
    public void autonomousInit() {
        
        
       
        // Verde indica que o WPILib entrou realmente em Enabled.
        m_autonomousCommand = m_robotContainer.getAutonomousCommand();

        // schedule the autonomous command (example)
        if (m_autonomousCommand != null) {
          m_autonomousCommand.schedule();
        }
    }
    
  }